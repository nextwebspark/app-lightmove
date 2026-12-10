package app.lightmove.api.outreach;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Fails the activity line every sent email writes, so the send's own record rolls back after the email went and the
 * last-resort path runs. Installed and dropped by the fixture superuser; the suite shares one database.
 */
final class SendRecordFailure {

    private SendRecordFailure() {
    }

    static void during(JdbcTemplate superuser, Work work) throws Exception {
        superuser.execute("""
                CREATE FUNCTION test_fail_email_sent() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    IF NEW.kind = 'EMAIL_SENT' THEN
                        RAISE EXCEPTION 'recording the sent email fails';
                    END IF;
                    RETURN NEW;
                END $$""");
        superuser.execute("CREATE TRIGGER test_fail_email_sent BEFORE INSERT ON app_lm_person_activity "
                + "FOR EACH ROW EXECUTE FUNCTION test_fail_email_sent()");
        try {
            work.run();
        } finally {
            superuser.execute("DROP TRIGGER test_fail_email_sent ON app_lm_person_activity");
            superuser.execute("DROP FUNCTION test_fail_email_sent()");
        }
    }

    @FunctionalInterface
    interface Work {
        void run() throws Exception;
    }
}
