package com.fundpulse.ingestion.adapter.nse;

import com.fundpulse.ingestion.source.PriceConnectionException;
import com.fundpulse.ingestion.source.PriceSession;
import com.fundpulse.ingestion.source.PriceSource;
import com.fundpulse.ingestion.source.PriceSourceException;
import com.fundpulse.marketdata.api.PriceRecord;
import com.fundpulse.marketdata.api.SecurityRecord;
import com.jcraft.jsch.ChannelSftp;
import com.jcraft.jsch.JSch;
import com.jcraft.jsch.JSchException;
import com.jcraft.jsch.Session;
import com.jcraft.jsch.SftpException;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * NSE's licensed "one-minute snapshot, delayed by 15 minutes" for the cash market, read over SFTP. This is a paid
 * service. FundPulse does not collect prices from NSE's website, whose terms prohibit automated collection.
 */
@Component
@ConditionalOnProperty(name = "fundpulse.market-data.provider", havingValue = "NSE_SNAPSHOT15")
class NseSnapshotPriceSource implements PriceSource {

    private static final Logger log = LoggerFactory.getLogger(NseSnapshotPriceSource.class);
    private static final DateTimeFormatter FOLDER = DateTimeFormatter.ofPattern("MMMMddyyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DAILY_FILE_DATE = DateTimeFormatter.ofPattern("ddMMyyyy");
    private static final Pattern PRICE_FILE = Pattern.compile("(\\d{1,5})\\.mkt(\\.gz)?");
    private static final int CONNECTION_ATTEMPTS = 3;
    private static final int SECURITY_LOOK_BACK_DAYS = 15;

    private final NseSnapshotSettings settings;

    NseSnapshotPriceSource(NseSnapshotSettings settings) {
        this.settings = settings;
    }

    @Override
    public String providerCode() {
        return "NSE_SNAPSHOT15";
    }

    /** Tries the configured servers in turn. A refused login is not retried, so NSE does not see repeated failures. */
    @Override
    public PriceSession open(Set<String> isins) {
        for (int attempt = 1; ; attempt++) {
            String host = settings.hosts().get((attempt - 1) % settings.hosts().size());
            try {
                return connect(host);
            } catch (JSchException e) {
                boolean refused = e.getMessage() != null
                        && (e.getMessage().startsWith("Auth") || e.getMessage().contains("HostKey"));
                if (refused || attempt == CONNECTION_ATTEMPTS) {
                    throw new PriceSourceException("Could not connect to " + host + ": " + e.getMessage(), e);
                }
                log.warn("Connection to {} failed on attempt {}: {}", host, attempt, e.getMessage());
                pause(settings.retryDelay().multipliedBy(attempt));
            }
        }
    }

    private PriceSession connect(String host) throws JSchException {
        JSch jsch = new JSch();
        jsch.setKnownHosts(settings.knownHostsFile().toString());
        if (settings.privateKeyPassphrase().isEmpty()) {
            jsch.addIdentity(settings.privateKeyFile().toString());
        } else {
            jsch.addIdentity(settings.privateKeyFile().toString(), settings.privateKeyPassphrase());
        }
        int timeout = Math.toIntExact(settings.timeout().toMillis());
        Session session = jsch.getSession(settings.username(), host, settings.port());
        session.setConfig("StrictHostKeyChecking", "yes");
        session.setConfig("PreferredAuthentications", "publickey");
        session.setTimeout(timeout);
        try {
            session.connect(timeout);
            ChannelSftp channel = (ChannelSftp) session.openChannel("sftp");
            channel.connect(timeout);
            return new SftpSession(session, channel);
        } catch (JSchException e) {
            session.disconnect();
            throw e;
        }
    }

    private static void pause(Duration delay) {
        sleep(delay.plusMillis(ThreadLocalRandom.current().nextLong(delay.toMillis() / 2 + 1)));
    }

    private static void sleep(Duration time) {
        try {
            Thread.sleep(time);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PriceSourceException("Interrupted while waiting for NSE.", e);
        }
    }

    private final class SftpSession implements PriceSession {

        private final Session session;
        private final ChannelSftp channel;
        private final Set<String> keptTokens = new HashSet<>();
        private long nextRequestAt = System.nanoTime();

        SftpSession(Session session, ChannelSftp channel) {
            this.session = session;
            this.channel = channel;
        }

        /** The file is written once at the end of a day, so during the day the previous one is the latest. */
        @Override
        public SecurityList securities(LocalDate date) {
            for (int daysBack = 0; daysBack <= SECURITY_LOOK_BACK_DAYS; daysBack++) {
                LocalDate day = date.minusDays(daysBack);
                byte[] file = download(folder("SECURITY", day) + "/Securities.dat");
                if (file != null) {
                    List<SecurityRecord> kept =
                            NseSnapshotFormat.securities(file, settings.recordTrailerBytes()).stream()
                                    .filter(security -> settings.series().contains(security.series()))
                                    .toList();
                    kept.forEach(security -> keptTokens.add(security.token()));
                    return new SecurityList(day, kept);
                }
            }
            throw new PriceSourceException(
                    "NSE has no Securities.dat for the " + SECURITY_LOOK_BACK_DAYS + " days before " + date + ".");
        }

        @Override
        public List<String> priceFiles(LocalDate tradeDate, Instant now) {
            waitForTurn();
            try {
                return channel.ls(folder("DATA", tradeDate)).stream()
                        .map(ChannelSftp.LsEntry::getFilename)
                        .filter(name -> PRICE_FILE.matcher(name).matches())
                        .sorted(Comparator.comparingInt(SftpSession::number))
                        .toList();
            } catch (SftpException e) {
                if (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) {
                    return List.of();
                }
                throw failure("Could not list NSE price files", e);
            }
        }

        /** Drops series that are not kept. {@link #securities} must be called first. */
        @Override
        public PriceFile read(LocalDate tradeDate, String fileName) {
            byte[] file = download(folder("DATA", tradeDate) + "/" + fileName);
            if (file == null) {
                throw new PriceSourceException("NSE price file " + fileName + " is no longer there.");
            }
            List<PriceRecord> prices = NseSnapshotFormat.prices(file, settings.recordTrailerBytes()).stream()
                    .filter(price -> keptTokens.contains(price.token()))
                    .toList();
            return new PriceFile(sha256(file), prices);
        }

        @Override
        public Optional<DailyFile> dailyPrices(LocalDate tradeDate) {
            String name = "CMBhavcopy_" + DAILY_FILE_DATE.format(tradeDate) + ".txt";
            byte[] file = download(folder("BHAVCOPY", tradeDate) + "/" + name);
            if (file == null) {
                return Optional.empty();
            }
            return Optional.of(new DailyFile(name, sha256(file), NseSnapshotFormat.dailyPrices(file).stream()
                    .filter(price -> settings.series().contains(price.series()))
                    .toList()));
        }

        @Override
        public void close() {
            channel.disconnect();
            session.disconnect();
        }

        private byte[] download(String path) {
            waitForTurn();
            try (InputStream in = channel.get(path)) {
                byte[] content = in.readNBytes(NseSnapshotFormat.MAX_UNCOMPRESSED_BYTES + 1);
                if (content.length > NseSnapshotFormat.MAX_UNCOMPRESSED_BYTES) {
                    throw new PriceSourceException("NSE file " + path + " is too large.");
                }
                return content;
            } catch (SftpException e) {
                if (e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE) {
                    return null;
                }
                throw failure("Could not download " + path, e);
            } catch (IOException e) {
                throw new PriceConnectionException("The connection was lost while downloading " + path + ".", e);
            }
        }

        /** After a timeout or a lost connection the channel is in an unknown state and must not be used again. */
        private PriceSourceException failure(String action, SftpException e) {
            boolean lost = !channel.isConnected() || !session.isConnected() || e.getCause() instanceof IOException
                    || e.getCause() instanceof JSchException;
            String message = action + ": " + e.getMessage();
            return lost ? new PriceConnectionException(message, e) : new PriceSourceException(message, e);
        }

        private void waitForTurn() {
            long nanos = nextRequestAt - System.nanoTime();
            if (nanos > 0) {
                sleep(Duration.ofNanos(nanos));
            }
            nextRequestAt = System.nanoTime() + settings.requestGap().toNanos();
        }

        private String folder(String kind, LocalDate date) {
            return settings.productRoot() + "/" + kind + "/" + FOLDER.format(date);
        }

        private static int number(String fileName) {
            Matcher matcher = PRICE_FILE.matcher(fileName);
            return matcher.matches() ? Integer.parseInt(matcher.group(1)) : 0;
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
