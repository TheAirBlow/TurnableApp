package ru.theairblow.turnable.config

/** Local ports reserved per client: its base port plus one per extra route. */
const val PORTS_PER_ENTRY = 8

/** A random base port whose whole [PORTS_PER_ENTRY] block avoids [taken]. */
fun randomLocalPort(taken: Set<Int>): Int {
    while (true) {
        val p = kotlin.random.Random.nextInt(20000, 60000)
        if ((p until p + PORTS_PER_ENTRY).none { it in taken }) return p
    }
}

/**
 * Loopback listen addresses honoring each route's `port_hint`; routes without one follow [basePort].
 * [hints] is in route order, and a hint of 0 means the route suggests none.
 */
fun listenAddrsFor(hints: List<Int>, basePort: Int): List<String> =
    if (hints.isEmpty()) listOf("127.0.0.1:$basePort")
    else hints.mapIndexed { i, p -> "127.0.0.1:${if (p > 0) p else basePort + i}" }

/** One `host:port` per line, as the edit form takes them. */
val listenAddrPattern = Regex("""^[^\s:]+:\d{1,5}$|^\[[0-9a-fA-F:]+]:\d{1,5}$""")
