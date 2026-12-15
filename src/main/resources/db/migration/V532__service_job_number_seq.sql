-- Service job numbers must be concurrency-safe: back the JOB-<n> format with a
-- database sequence instead of System.currentTimeMillis(), which collides when two
-- jobs are created in the same millisecond (raw unique-violation 500s).
CREATE SEQUENCE IF NOT EXISTS service_job_number_seq
    START WITH 1000
    INCREMENT BY 1
    MINVALUE 1000;
