package org.octopusden.octopus.license.notices.model

/** How one library version's notice was had, for the server to count (design, Decision 15). */
enum class LookupOutcome {
    READ,

    /** Read by an earlier report. */
    CACHED,

    /** Waited for another report's read of the same version. */
    SHARED,

    /** A read failed; its notice is decided from what was read, and not kept. */
    FAILED,

    /** The report stopped waiting past its budget; it got `UNKNOWN`, and the read goes on for later reports. */
    TIMED_OUT,
}
