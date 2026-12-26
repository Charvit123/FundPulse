package com.fundpulse.ingestion.adapter.nse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.List;
import org.apache.sshd.common.config.keys.PublicKeyEntry;
import org.apache.sshd.common.file.virtualfs.VirtualFileSystemFactory;
import org.apache.sshd.common.keyprovider.KeyPairProvider;
import org.apache.sshd.server.SshServer;
import org.apache.sshd.sftp.server.SftpSubsystemFactory;
import org.springframework.util.FileSystemUtils;

/** A local SFTP server that stands in for NSE's. Keys are made for each test run. */
public final class NseServer implements AutoCloseable {

    private final Path directory;
    private final SshServer server;

    public NseServer(Path directory) throws IOException, GeneralSecurityException {
        this.directory = directory;
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair hostKey = generator.generateKeyPair();
        KeyPair clientKey = generator.generateKeyPair();
        Files.createDirectories(root());

        server = SshServer.setUpDefaultServer();
        server.setHost("127.0.0.1");
        server.setKeyPairProvider(KeyPairProvider.wrap(hostKey));
        server.setPublickeyAuthenticator((user, key, session) ->
                user.equals("subscriber") && key.equals(clientKey.getPublic()));
        server.setSubsystemFactories(List.of(new SftpSubsystemFactory()));
        server.setFileSystemFactory(new VirtualFileSystemFactory(root()));
        server.start();

        Files.writeString(privateKey(), "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(clientKey.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n");
        Files.writeString(knownHosts(), "[127.0.0.1]:" + port() + " "
                + PublicKeyEntry.toString(hostKey.getPublic()) + "\n");
    }

    public int port() {
        return server.getPort();
    }

    public Path privateKey() {
        return directory.resolve("client-key");
    }

    public Path knownHosts() {
        return directory.resolve("known-hosts");
    }

    public void put(String path, byte[] content) throws IOException {
        Path file = root().resolve(path);
        Files.createDirectories(file.getParent());
        Files.write(file, content);
    }

    public void removeFiles() throws IOException {
        FileSystemUtils.deleteRecursively(root());
        Files.createDirectories(root());
    }

    /** Cuts every connection, as a network failure would. New ones are accepted. */
    public void dropConnections() {
        server.getActiveSessions().forEach(session -> session.close(true));
    }

    private Path root() {
        return directory.resolve("files");
    }

    @Override
    public void close() throws IOException {
        server.stop(true);
    }
}
