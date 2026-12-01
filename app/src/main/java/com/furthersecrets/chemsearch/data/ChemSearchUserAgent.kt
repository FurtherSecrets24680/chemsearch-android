package com.furthersecrets.chemsearch.data

import com.furthersecrets.chemsearch.BuildConfig

/**
 * User-Agent sent with every outbound HTTP request.
 *
 * Wikimedia, GitHub and NCI/CADD all ask clients to identify themselves, and
 * the value should carry the running version so a server log points at the
 * build that made the request. Several call sites used to hardcode
 * `ChemSearch/1.0` (or a bare `ChemSearch Android`), which drifted away from
 * `BuildConfig.VERSION_NAME` on every release.
 */
val CHEMSEARCH_USER_AGENT: String =
    "ChemSearch/${BuildConfig.VERSION_NAME} (Android; github.com/FurtherSecrets24680)"
