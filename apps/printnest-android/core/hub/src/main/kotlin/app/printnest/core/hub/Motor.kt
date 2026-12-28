package app.printnest.core.hub

import app.printnest.core.design.Bag
import app.printnest.core.design.Json
import kotlin.math.roundToLong

enum class Wheels(val label: String) { BIKE("Two-wheeler"), CAR("Private car") }

enum class Cover(val label: String) { LIABILITY("Third party only"), PACKAGE("Package"), DAMAGE("Own damage only") }

/** The questions of the calculator. [size] is in cc, or in kW for an electric vehicle. */
data class MotorAsk(
    val wheels: Wheels = Wheels.CAR, val electric: Boolean = false, val size: Int = 1197, val years: Double = 3.0, val bigCity: Boolean = false, val cover: Cover = Cover.PACKAGE,
    /** The insured value in rupees. */
    val idv: Long = 0, val noClaim: Int = 0, val discount: Double = 0.0,
    /** Electrical and other extras in rupees, and the value of a gas kit. */
    val extras: Long = 0, val gasKit: Long = 0, val zeroDep: Boolean = false, val zeroDepRate: Double = 0.4, val otherAddOns: Long = 0,
    val ownerAccident: Boolean = true, val paidDriver: Boolean = false, val passengers: Int = 0,
)

/** The prices that change from time to time. The user can correct every one of them. */
data class MotorRates(
    /** Third party, a year, by size: up to the first number, up to the second, and so on. */
    val bike: List<Pair<Int, Long>> = listOf(75 to 538, 150 to 714, 350 to 1366, ANY to 2804),
    val car: List<Pair<Int, Long>> = listOf(1000 to 2094, 1500 to 3416, ANY to 7897),
    val electricBike: List<Pair<Int, Long>> = listOf(3 to 457, 7 to 607, 16 to 1161, ANY to 2383),
    val electricCar: List<Pair<Int, Long>> = listOf(30 to 1780, 65 to 2904, ANY to 6712),
    val ownerAccident: Long = 275, val paidDriver: Long = 50, val tax: Double = 18.0,
) {
    /** The words in which the phone keeps them. */
    fun words(): String {
        fun list(l: List<Pair<Int, Long>>) = l.map { (to, price) -> listOf(if (to == ANY) 0 else to, price) }
        return Json.write(mapOf("bike" to list(bike), "car" to list(car), "electricBike" to list(electricBike), "electricCar" to list(electricCar), "ownerAccident" to ownerAccident, "paidDriver" to paidDriver, "tax" to tax))
    }

    companion object {
        const val ANY = Int.MAX_VALUE

        /** What is missing or makes no sense stays as it was in the beginning. */
        fun read(text: String): MotorRates {
            val usual = MotorRates()
            val bag = Bag.of(text) ?: return usual
            fun list(name: String, old: List<Pair<Int, Long>>): List<Pair<Int, Long>> {
                val new = bag.list(name).mapNotNull { row -> (row as? List<*>)?.takeIf { it.size == 2 }?.let { (to, price) -> ((to as? Number)?.toInt() ?: return@mapNotNull null) to ((price as? Number)?.toLong() ?: return@mapNotNull null) } }.map { (to, price) -> (if (to == 0) ANY else to) to price }
                return if (new.map { it.first } == old.map { it.first } && new.all { it.second >= 0 }) new else old
            }
            fun one(name: String, old: Double) = bag.number(name, old).takeIf { it >= 0 } ?: old
            return MotorRates(list("bike", usual.bike), list("car", usual.car), list("electricBike", usual.electricBike), list("electricCar", usual.electricCar), one("ownerAccident", usual.ownerAccident.toDouble()).toLong(), one("paidDriver", usual.paidDriver.toDouble()).toLong(), one("tax", usual.tax))
        }
    }
}

/** One line of the result. */
data class Item(val label: String, val rupees: Double)

data class MotorResult(val items: List<Item>, val damage: Double, val liability: Double, val tax: Double) {
    val net: Double get() = damage + liability
    val total: Long get() = (net + tax).roundToLong()
}

/**
 * Works out the premium of a motor policy as an estimate: the damage part from the rates of the old motor tariff, on
 * which insurers give their discounts, and the third party part from the notified prices.
 */
object Motor {
    private fun rate(ask: MotorAsk): Double {
        val age = if (ask.years <= 5) 0 else if (ask.years <= 10) 1 else 2
        val zone = if (ask.bigCity) 0 else 1
        val row = if (ask.wheels == Wheels.CAR) when { ask.size <= 1000 -> 0; ask.size <= 1500 -> 1; else -> 2 } else when { ask.size <= 150 -> 0; ask.size <= 350 -> 1; else -> 2 }
        val table = if (ask.wheels == Wheels.CAR) CAR else BIKE
        return table[zone][age][if (ask.electric) 0 else row]
    }

    fun thirdParty(ask: MotorAsk, rates: MotorRates): Long {
        val list = when (ask.wheels) { Wheels.BIKE -> if (ask.electric) rates.electricBike else rates.bike; Wheels.CAR -> if (ask.electric) rates.electricCar else rates.car }
        return list.first { ask.size <= it.first }.second
    }

    fun work(ask: MotorAsk, rates: MotorRates = MotorRates()): MotorResult {
        val items = ArrayList<Item>()
        var damage = 0.0
        if (ask.cover != Cover.LIABILITY) {
            val percent = rate(ask)
            val basic = ask.idv * percent / 100
            items += Item("Own damage, ${show(percent)} % of the value", basic)
            var sum = basic
            if (ask.extras > 0) (ask.extras * 0.04).let { sum += it; items += Item("Extra equipment, 4 %", it) }
            if (ask.gasKit > 0) (ask.gasKit * 0.04).let { sum += it; items += Item("Gas kit, 4 %", it) }
            if (ask.discount > 0) (sum * ask.discount / 100).let { sum -= it; items += Item("Discount, ${show(ask.discount)} %", -it) }
            if (ask.noClaim > 0) (sum * ask.noClaim / 100).let { sum -= it; items += Item("No claim bonus, ${ask.noClaim} %", -it) }
            if (ask.zeroDep) (ask.idv * ask.zeroDepRate / 100).let { sum += it; items += Item("Zero depreciation, ${show(ask.zeroDepRate)} %", it) }
            if (ask.otherAddOns > 0) ask.otherAddOns.toDouble().let { sum += it; items += Item("Other add-ons", it) }
            damage = sum
        }
        var liability = 0.0
        if (ask.cover != Cover.DAMAGE) {
            val tp = thirdParty(ask, rates).toDouble()
            liability += tp
            items += Item("Third party", tp)
            if (ask.gasKit > 0) { liability += 60; items += Item("Third party for the gas kit", 60.0) }
            if (ask.ownerAccident) { liability += rates.ownerAccident; items += Item("Accident cover for the owner", rates.ownerAccident.toDouble()) }
            if (ask.paidDriver) { liability += rates.paidDriver; items += Item("Paid driver", rates.paidDriver.toDouble()) }
            if (ask.passengers > 0) (ask.passengers * 50.0).let { liability += it; items += Item("Accident cover for ${ask.passengers} passengers", it) }
        }
        return MotorResult(items, damage, liability, (damage + liability) * rates.tax / 100)
    }

    /** What a vehicle is still worth, from its price when it was new, by the steps that all insurers use up to five years. */
    fun value(price: Long, years: Double): Long = (price * (100 - when {
        years <= 0.5 -> 5
        years <= 1 -> 15
        years <= 2 -> 20
        years <= 3 -> 30
        years <= 4 -> 40
        years <= 5 -> 50
        else -> (50 + ((years - 5) * 5).toInt()).coerceAtMost(85)
    }) / 100.0).roundToLong()

    /** The bonus of the next year when there was no claim. */
    fun nextBonus(now: Int): Int = when { now < 20 -> 20; now < 25 -> 25; now < 35 -> 35; now < 45 -> 45; else -> 50 }

    val BONUS = listOf(0, 20, 25, 35, 45, 50)

    private fun show(v: Double): String = if (v == Math.rint(v)) v.toLong().toString() else "%.3f".format(v).trimEnd('0').trimEnd('.')

    // By zone (big cities, everywhere else), age (up to 5, up to 10, older) and size.
    private val CAR = listOf(listOf(listOf(3.127, 3.283, 3.440), listOf(3.283, 3.447, 3.612), listOf(3.362, 3.529, 3.698)), listOf(listOf(3.039, 3.191, 3.343), listOf(3.191, 3.351, 3.510), listOf(3.267, 3.430, 3.594)))
    private val BIKE = listOf(listOf(listOf(1.708, 1.793, 1.879), listOf(1.793, 1.883, 1.973), listOf(1.836, 1.928, 2.020)), listOf(listOf(1.676, 1.760, 1.844), listOf(1.760, 1.848, 1.936), listOf(1.802, 1.892, 1.982)))
}
