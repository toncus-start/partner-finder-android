package com.partnerfinder.app.models;

/**
 * JSON returned by GET /api/partners/search. Only the fields declared here
 * are deserialized; any other JSON keys are ignored by Gson.
 *
 * Note: backend serializes LocalDateTime as an ISO-8601 string, e.g.
 *       "2024-12-31T23:59:59", so we keep it as a String on the client.
 *
 * Aligned with the latest backend (PartnerDTO): {@code age} (nullable) and
 * {@code interests} (comma-separated, nullable) are the advanced-search
 * fields added alongside the minAge/maxAge/interests filters.
 */
public class Partner {

    private int privateNo;
    private String name;
    private String gender;
    private String uid;
    private String email;
    private String country;
    private String state;
    private String androidId;
    private String nextBillingDate;
    private Integer age;
    private String interests;

    public int getPrivateNo() {
        return privateNo;
    }

    public String getName() {
        return name;
    }

    public String getGender() {
        return gender;
    }

    public String getUid() {
        return uid;
    }

    public String getEmail() {
        return email;
    }

    public String getCountry() {
        return country;
    }

    public String getState() {
        return state;
    }

    public String getAndroidId() {
        return androidId;
    }

    public String getNextBillingDate() {
        return nextBillingDate;
    }

    /** Age in years, or null when the backend has no value. */
    public Integer getAge() {
        return age;
    }

    /** Comma-separated interest tags, e.g. "music, travel", or null. */
    public String getInterests() {
        return interests;
    }
}