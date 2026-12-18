package com.chombb.retroflix.core

/**
 * Gives each controller its player number (port 0 = player 1) in the order the controllers are
 * first USED in this game, not the order Android numbered them.
 *
 * Why: PPSSPP (PSP) and most cores read only player 1. When Android lists another device first
 * (a phantom joystick on the TV box, a remote that looks like a gamepad, the second half of a
 * controller), ordering by Android's number put the real controller's analog stick on player 2,
 * so the stick did nothing in PSP games even though the D-pad still worked.
 *
 * Some controllers show up to Android as TWO devices: one with the buttons, one with the sticks.
 * A device that only ever moves sticks, made by the same maker/model as a controller already in
 * use, shares that controller's player number.
 *
 * Pure Kotlin (no Android types) so it can be unit tested. One instance per game process.
 */
class PlayerPorts(private val maxPorts: Int = 4) {
    /** What we need to know about an input device. vendor/product are 0 when Android doesn't say. */
    data class Device(val id: Int, val vendor: Int = 0, val product: Int = 0)

    private val order = ArrayList<Int>()
    private val withButtons = HashSet<Int>()
    private val sticksOf = HashMap<Int, Int>() // stick-only device id -> controller id it belongs to
    private val models = HashMap<Int, Pair<Int, Int>>()

    /** A controller button was pressed on [d]: its player number. */
    @Synchronized
    fun onButton(d: Device): Int {
        models[d.id] = d.vendor to d.product
        withButtons += d.id
        sticksOf.remove(d.id) // it has buttons of its own: it is a controller, not a stick half
        if (d.id !in order) order += d.id
        return portOf(d.id)
    }

    /**
     * A stick / hat moved on [d]; [active] is true when it is really pushed (not resting or noise).
     * Returns its player number, or -1 when a device that was never used only reports a resting
     * stick (it must not take player 1 away from the real controller).
     */
    @Synchronized
    fun onMotion(d: Device, active: Boolean): Int {
        models[d.id] = d.vendor to d.product
        sticksOf[d.id]?.let { owner -> if (owner in order) return portOf(owner) }
        if (d.id in order) return portOf(d.id)
        if (!active) return -1
        if (d.id !in withButtons && d.vendor != 0 && d.product != 0) {
            val owner = order.firstOrNull { it in withButtons && models[it] == (d.vendor to d.product) && it !in sticksOf.values }
            if (owner != null) {
                sticksOf[d.id] = owner
                return portOf(owner)
            }
        }
        order += d.id
        return portOf(d.id)
    }

    /** [id] was unplugged: the players after it move up. */
    @Synchronized
    fun forget(id: Int) {
        order.remove(id)
        withButtons.remove(id)
        models.remove(id)
        sticksOf.remove(id)
        sticksOf.entries.removeAll { it.value == id }
    }

    private fun portOf(id: Int) = order.indexOf(id).coerceIn(0, maxPorts - 1)

    companion object {
        /** A stick pushed less than this (of full range) counts as resting. */
        const val ACTIVE = 0.5f
    }
}
