package com.example.custom.core.backup

import android.content.Context
import com.example.custom.features.facebook.FacebookUsageRepository
import com.example.custom.features.night.NightModeRepository
import com.example.custom.features.night.NightModeScheduler
import com.example.custom.features.shabbat.ShabbatRepository
import com.example.custom.features.shabbat.ShabbatScheduler
import com.example.custom.features.shabbat.TzeitAngle
import java.io.InputStream

/** Versioned, allowlisted preferences only; no system grants or runtime/device state. */
internal object SettingsBackup {
    private const val MAX_BYTES = 32 * 1024
    private val ranges = mapOf("night.start" to 0..1439, "night.end" to 0..1439,
        "facebook.limit" to 1..20, "shabbat.offset" to -120..120,
        "shabbat.hour" to 0..23, "shabbat.minute" to 0..59,
        "shabbat.ring" to 1..300, "shabbat.gap" to 0..120)
    private val flags = listOf("alarm", "wifi", "bluetooth", "locationToggle", "batterySaver", "dnd", "autoSync")
    private val keys = ranges.keys + flags.map { "shabbat.$it" } + listOf("night.allow", "night.block", "shabbat.angle", "version")
    private val packageName = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

    data class Preview internal constructor(val fields: Map<String, String>) {
        fun number(key: String) = fields.getValue(key).toInt()
        fun flag(key: String) = fields.getValue("shabbat.$key").toBooleanStrict()
        fun packages(key: String) = fields.getValue(key).split(',').filter { it.isNotEmpty() }.toSet()
        fun serialize() = fields.entries.joinToString("\n", postfix = "\n") { "${it.key}=${it.value}" }
    }

    fun read(stream: InputStream): Preview {
        val buffer = ByteArray(4096)
        val output = java.io.ByteArrayOutputStream()
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            require(output.size() + count <= MAX_BYTES)
            output.write(buffer, 0, count)
        }
        return parse(output.toString("UTF-8"))
    }

    fun parse(text: String): Preview {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_BYTES)
        val fields = linkedMapOf<String, String>()
        for (line in text.trimEnd('\r', '\n').lineSequence()) {
            val parts = line.split('=', limit = 2)
            require(parts.size == 2 && parts[0] in keys && parts[0] !in fields)
            fields[parts[0]] = parts[1]
        }
        require(fields.keys == keys && fields["version"] == "1")
        val validated = Preview(fields.toMap())
        ranges.forEach { (key, range) -> require(validated.number(key) in range) }
        flags.forEach { validated.flag(it) }
        require(TzeitAngle.entries.any { it.name == fields["shabbat.angle"] })
        val allowed = validated.packages("night.allow")
        val blocked = validated.packages("night.block")
        require(allowed.intersect(blocked).isEmpty())
        require((allowed + blocked).size <= 500 && (allowed + blocked).all { it.length <= 200 && packageName.matches(it) })
        return validated
    }

    fun capture(context: Context): Preview {
        val n = NightModeRepository.load(context)
        val s = ShabbatRepository.load(context)
        val f = FacebookUsageRepository.load(context)
        val values = linkedMapOf<String, Any>("version" to 1, "night.start" to n.startMinutesOfDay,
            "night.end" to n.endMinutesOfDay, "night.allow" to n.customAllowedPackages.sorted().joinToString(","),
            "night.block" to n.customBlockedPackages.sorted().joinToString(","), "facebook.limit" to f.dailyLimitMinutes,
            "shabbat.offset" to s.sunsetOffsetMinutes, "shabbat.angle" to s.tzeitAngle.name,
            "shabbat.hour" to s.alarmHour, "shabbat.minute" to s.alarmMinute, "shabbat.ring" to s.alarmRingSeconds,
            "shabbat.gap" to s.alarmGapMinutes, "shabbat.alarm" to s.alarmEnabled, "shabbat.wifi" to s.toggleWifi,
            "shabbat.bluetooth" to s.toggleBluetooth, "shabbat.locationToggle" to s.toggleLocation,
            "shabbat.batterySaver" to s.toggleBatterySaver, "shabbat.dnd" to s.toggleDoNotDisturb, "shabbat.autoSync" to s.toggleAutoSync)
        return parse(values.entries.joinToString("\n") { "${it.key}=${it.value}" })
    }

    fun apply(context: Context, draft: Preview) {
        val v = parse(draft.serialize())
        val night = NightModeRepository.load(context)
        val newNight = night.copy(startMinutesOfDay = v.number("night.start"), endMinutesOfDay = v.number("night.end"))
        check(!ShabbatRepository.load(context).isShabbatModeActive && !night.shouldEnforce() &&
            !newNight.shouldEnforce())
        // Update preferences only; existing mode enable flags, current device settings and permissions are untouched.
        NightModeRepository.update(context) { n -> n.copy(startMinutesOfDay = v.number("night.start"),
            endMinutesOfDay = v.number("night.end"), customAllowedPackages = v.packages("night.allow"),
            customBlockedPackages = v.packages("night.block")) }
        FacebookUsageRepository.setDailyLimitMinutes(context, v.number("facebook.limit"))
        ShabbatRepository.update(context) { s -> s.copy(sunsetOffsetMinutes = v.number("shabbat.offset"),
            tzeitAngle = TzeitAngle.valueOf(v.fields.getValue("shabbat.angle")), alarmHour = v.number("shabbat.hour"),
            alarmMinute = v.number("shabbat.minute"), alarmRingSeconds = v.number("shabbat.ring"),
            alarmGapMinutes = v.number("shabbat.gap"), alarmEnabled = v.flag("alarm"), toggleWifi = v.flag("wifi"),
            toggleBluetooth = v.flag("bluetooth"), toggleLocation = v.flag("locationToggle"), toggleBatterySaver = v.flag("batterySaver"),
            toggleDoNotDisturb = v.flag("dnd"), toggleAutoSync = v.flag("autoSync")) }
        NightModeScheduler.scheduleNext(context)
        ShabbatScheduler.scheduleAll(context)
    }
}
