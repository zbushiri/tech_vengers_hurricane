package model;

/**
 * Whether a user has reported themselves safe.
 * @author Team Tech-vengers
 */
public enum SafetyStatusType {
    /**
     * The user marked themselves safe.
     */
    SAFE,
    /** The user reported that they are unsafe. */
    UNSAFE,
    /**
     * The user has not checked in.
     */
    UNKNOWN
}
