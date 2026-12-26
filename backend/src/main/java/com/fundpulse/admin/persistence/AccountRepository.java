package com.fundpulse.admin.persistence;

import com.fundpulse.admin.domain.Account;
import com.fundpulse.admin.domain.Role;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {

    private final JdbcClient jdbc;

    AccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Account> find(long id) {
        return jdbc.sql("SELECT * FROM admin_account WHERE id = :id").param("id", id)
                .query((rs, row) -> account(rs)).optional();
    }

    public Optional<Account> find(String username) {
        return jdbc.sql("SELECT * FROM admin_account WHERE username = :username").param("username", username)
                .query((rs, row) -> account(rs)).optional();
    }

    /** Creates the account or replaces everything about it, which ends its sessions and opens it if it was locked. */
    public void save(String username, Role role, String passwordHash, String codeSecret, Instant now) {
        jdbc.sql("""
                        INSERT INTO admin_account (username, role, password_hash, code_secret, changed_at)
                        VALUES (:username, :role, :hash, :secret, :now)
                        ON CONFLICT (username) DO UPDATE
                        SET role = excluded.role, password_hash = excluded.password_hash,
                            code_secret = excluded.code_secret, last_code_step = NULL, failed_sign_ins = 0,
                            locked_until = NULL, disabled = FALSE, changed_at = excluded.changed_at,
                            credentials_version = admin_account.credentials_version + 1
                        """)
                .param("username", username)
                .param("role", role.name())
                .param("hash", passwordHash)
                .param("secret", codeSecret)
                .param("now", Timestamp.from(now))
                .update();
    }

    public void disable(String username, Instant now) {
        jdbc.sql("""
                        UPDATE admin_account
                        SET disabled = TRUE, credentials_version = credentials_version + 1, changed_at = :now
                        WHERE username = :username
                        """)
                .param("username", username)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * Records a sign-in, unless the account has changed or was locked in the meantime, or the code was used before.
     *
     * @param codeStep null when the account has no one-time codes
     */
    public boolean accept(Account account, Long codeStep, Instant now) {
        return jdbc.sql("""
                        UPDATE admin_account
                        SET failed_sign_ins = 0, locked_until = NULL,
                            last_code_step = COALESCE(:step::BIGINT, last_code_step)
                        WHERE id = :id AND credentials_version = :version AND NOT disabled
                          AND (locked_until IS NULL OR locked_until <= :now)
                          AND (:step::BIGINT IS NULL OR last_code_step IS NULL OR last_code_step < :step::BIGINT)
                        """)
                .param("id", account.id())
                .param("version", account.version())
                .param("step", codeStep)
                .param("now", Timestamp.from(now))
                .update() == 1;
    }

    /** Counts a wrong attempt. Returns true when it was one too many and the account is locked now. */
    public boolean refuse(Account account, int allowed, Duration lock, Instant now) {
        return jdbc.sql("""
                        UPDATE admin_account
                        SET failed_sign_ins = CASE WHEN failed_sign_ins + 1 >= :allowed THEN 0
                                                   ELSE failed_sign_ins + 1 END,
                            locked_until = CASE WHEN failed_sign_ins + 1 >= :allowed THEN :until::TIMESTAMPTZ END
                        WHERE id = :id AND (locked_until IS NULL OR locked_until <= :now)
                        RETURNING locked_until IS NOT NULL
                        """)
                .param("allowed", allowed)
                .param("until", Timestamp.from(now.plus(lock)))
                .param("id", account.id())
                .param("now", Timestamp.from(now))
                .query(Boolean.class)
                .optional().orElse(false);
    }

    private static Account account(ResultSet rs) throws SQLException {
        Timestamp locked = rs.getTimestamp("locked_until");
        return new Account(rs.getLong("id"), rs.getString("username"), Role.valueOf(rs.getString("role")),
                rs.getString("password_hash"), rs.getString("code_secret"),
                locked == null ? null : locked.toInstant(), rs.getInt("credentials_version"),
                rs.getBoolean("disabled"));
    }
}
