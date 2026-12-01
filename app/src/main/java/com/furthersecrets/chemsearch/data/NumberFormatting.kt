package com.furthersecrets.chemsearch.data

import java.util.Locale

/**
 * Number formatting for chemistry values.
 *
 * Chemistry data is written with a dot decimal separator (PubChem, periodic
 * tables, textbooks), and the app mixes those values with its own computed
 * results. Formatting computed numbers with the device locale produced
 * "58,44 g/mol" next to "58.44" on German/French/Portuguese devices, so every
 * numeric readout goes through these helpers with a fixed US locale.
 *
 * User-entered input is still parsed permissively by the individual tools.
 */
fun formatDecimal(value: Double, decimals: Int): String =
    String.format(Locale.US, "%.${decimals}f", value)

/** Scientific notation with a dot decimal separator, e.g. `1.500e-07`. */
fun formatScientific(value: Double, decimals: Int = 3): String =
    String.format(Locale.US, "%.${decimals}e", value)

/** Integer-grouped count, e.g. `1,532`. */
fun formatCount(value: Long): String = String.format(Locale.US, "%,d", value)
