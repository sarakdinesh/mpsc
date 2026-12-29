package com.universalremote.tools.catalog

import com.universalremote.core.model.DeviceCategory
import com.universalremote.core.model.KeyNames
import com.universalremote.core.model.RemoteKey
import com.universalremote.core.model.VerificationStatus
import com.universalremote.protocols.ir.FlipperIrFile
import com.universalremote.protocols.ir.IrCode
import com.universalremote.protocols.ir.IrDecoder
import com.universalremote.protocols.ir.IrEncoder
import com.universalremote.protocols.ir.IrProtocol
import com.universalremote.protocols.ir.IrSignal
import com.universalremote.protocols.ir.ProntoHex
import com.universalremote.protocols.ir.RawIr
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import kotlin.math.abs
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
private data class ExtractedProfile(
    val source: String,
    val path: String,
    val category: DeviceCategory,
    val brand: String,
    val model: String,
    val commands: List<ExtractedCommand>,
    /** Whole `.ir` file, for sources that use that format. */
    val ir: String? = null,
)

@Serializable
private data class ExtractedCommand(
    val name: String,
    val protocol: IrProtocol? = null,
    val address: Int? = null,
    val command: Int? = null,
    /** Null when the capture device didn't record it. */
    val carrier: Int? = null,
    val raw: List<Int>? = null,
    val sends: Int = 1,
    val pronto: String? = null,
)

private class Button(val key: RemoteKey?, val label: String, val signal: IrSignal)

private data class Source(val name: String, val url: String, val revision: String, val license: String, val notice: String)

private val sources = mapOf(
    "smartir" to Source(
        "SmartIR", "https://github.com/smartHomeHub/SmartIR", "cab2eae59134f5248d26e1043d5cacd5196ecdd1", "MIT",
        "Copyright (c) 2019 Vassilis Panos",
    ),
    "ha-infrared-protocols" to Source(
        "Home Assistant infrared-protocols", "https://github.com/home-assistant-libs/infrared-protocols",
        "4c8ca2e923247acdb0e2f75127fee074b356bf6e", "MIT", "Copyright (c) 2026 Home Assistant Team",
    ),
    "flipper-irdb" to Source(
        "Flipper-IRDB", "https://github.com/Lucaslhm/Flipper-IRDB", "677dcea60a8bcfb4071062bbb6bf518768505628", "CC0-1.0",
        "Only files contributed after the project adopted CC0 are included.",
    ),
    "irdb" to Source(
        "irdb", "https://github.com/probonopd/irdb", "3d8325f2e32d3a392220c02ebc1ada29fb03b3e6", "irdb License",
        "Contains/accesses irdb by Simon Peter and contributors, used under permission. For licensing details and for " +
            "information on how to contribute to the database, see https://github.com/probonopd/irdb",
    ),
)

/** Longest pattern ConsumerIrManager accepts. */
private const val MAX_TRANSMIT_MICROS = 2_000_000

private var decoded = 0
private var keptRaw = 0
private val rejected = mutableListOf<String>()

/** @param args optional output path, to try out a catalog without touching the one in the app */
fun main(args: Array<String>) {
    val input = File("tools/catalog/work/extracted.jsonl")
    require(input.exists()) { "Run tools/catalog/extract_sources.py first" }
    val json = Json { ignoreUnknownKeys = true }
    val profiles = input.readLines().map { json.decodeFromString<ExtractedProfile>(it) }
        .mapNotNull { profile -> buttons(profile).takeIf { it.isNotEmpty() }?.let { profile to it } }
        // The same remote often appears under several names; keep the one listed first.
        .distinctBy { (p, buttons) ->
            Triple(p.category, p.brand.lowercase(), buttons.map { it.label to it.signal }.toSet())
        }

    val output = File(args.firstOrNull() ?: "core/database/src/main/assets/catalog.db")
    write(output, profiles)
    println("${profiles.size} profiles, ${profiles.map { it.first.brand.lowercase() }.distinct().size} brands")
    println("signals decoded to a protocol: $decoded, kept as raw timings: $keptRaw, rejected: ${rejected.size}")
    rejected.take(15).forEach { println("  $it") }
    println("${output.length() / 1024} KiB -> $output")
}

private fun buttons(profile: ExtractedProfile): List<Button> {
    val named: List<Pair<String, IrSignal?>> = if (profile.ir != null) {
        val file = try {
            FlipperIrFile.parse(profile.ir)
        } catch (e: FlipperIrFile.FormatException) {
            rejected += "${profile.path}: ${e.message}"
            return emptyList()
        }
        file.skipped.forEach { rejected += "${profile.path}: $it" }
        file.buttons.map { it.name to canonical(it.signal, carrierKnown = true) }
    } else {
        profile.commands.map { c ->
            c.name to runCatching { c.toSignal() }.onFailure { rejected += "${profile.path}: ${c.name}: ${it.message}" }.getOrNull()
        }
    }

    val usedKeys = mutableSetOf<RemoteKey>()
    val result = mutableListOf<Button>()
    for ((name, signal) in named) {
        if (signal == null) continue
        if (!isSendable(signal)) {
            rejected += "${profile.path}: $name: too long to transmit"
            continue
        }
        val key = KeyNames.toKey(name, profile.category)
        if (key != null && result.any { it.key == key && it.signal == signal }) continue
        // Two different signals with the same meaning: the second stays available under its own name.
        val uniqueKey = key?.takeIf { usedKeys.add(it) }
        result += Button(uniqueKey, uniqueKey?.label ?: KeyNames.toLabel(name), signal)
    }

    // Datasets often list "on" and "off" even when the remote has one power button that does both.
    val on = result.firstOrNull { it.key == RemoteKey.POWER_ON }
    val off = result.firstOrNull { it.key == RemoteKey.POWER_OFF }
    if (on != null && off != null && on.signal == off.signal) {
        result.remove(off)
        result.remove(on)
        if (RemoteKey.POWER !in usedKeys) result.add(0, Button(RemoteKey.POWER, RemoteKey.POWER.label, on.signal))
    }
    return result
}

private fun ExtractedCommand.toSignal(): IrSignal = when {
    protocol != null -> IrCode(protocol, address!!, command!!)
    pronto != null -> canonical(ProntoHex.parse(pronto), carrierKnown = true)
    else -> {
        val single = RawIr(carrier ?: 38_000, raw!!)
        val signal = canonical(single, carrierKnown = carrier != null)
        // Captures that must be sent several times and end in a gap can simply be repeated.
        if (signal is RawIr && sends in 2..4 && signal.timings.size % 2 == 0) {
            signal.copy(timings = List(sends) { signal.timings }.flatten())
        } else {
            signal
        }
    }
}

/** Replaces raw timings by the protocol code they represent, but only if re-encoding gives the same code back. */
private fun canonical(signal: IrSignal, carrierKnown: Boolean): IrSignal {
    if (signal !is RawIr) return signal.also { decoded++ }
    val code = IrDecoder.decode(signal.timings)
        // A clearly different carrier means it only resembles the protocol.
        ?.takeIf { !carrierKnown || abs(it.carrierHz - signal.carrierHz) <= 3_000 }
        ?.takeIf { IrDecoder.decode(IrEncoder.encode(it).first.toList()) == it }
    if (code != null) decoded++ else keptRaw++
    return code ?: signal
}

private fun isSendable(signal: IrSignal) = IrEncoder.encode(signal).first.sumOf { it.toLong() } < MAX_TRANSMIT_MICROS

private fun write(output: File, profiles: List<Pair<ExtractedProfile, List<Button>>>) {
    val schemaFile = File("core/database/schemas/com.universalremote.core.database.catalog.CatalogDatabase")
        .listFiles().orEmpty().maxByOrNull { it.nameWithoutExtension.toInt() }
        ?: error("Room schema missing; run :core:database:kspDebugKotlin first")
    val schema = Json.parseToJsonElement(schemaFile.readText()).jsonObject.getValue("database").jsonObject

    output.absoluteFile.parentFile.mkdirs()
    output.delete()
    DriverManager.getConnection("jdbc:sqlite:$output").use { db ->
        db.autoCommit = false
        db.createStatement().use { statement ->
            for (entity in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
                val table = entity.getValue("tableName").jsonPrimitive.content
                val ddl = listOf(entity) + entity["indices"]?.jsonArray?.map { it.jsonObject }.orEmpty()
                ddl.forEach { statement.execute(it.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table)) }
            }
            schema.getValue("setupQueries").jsonArray.forEach { statement.execute(it.jsonPrimitive.content) }
            statement.execute("PRAGMA user_version = ${schema.getValue("version").jsonPrimitive.content}")
        }

        val usedSources = profiles.map { it.first.source }.distinct().sorted()
        db.insert("source", 6, usedSources.map { id ->
            val s = sources.getValue(id)
            listOf(id, s.name, s.url, s.revision, s.license, s.notice)
        })

        val brands = profiles.map { it.first.brand }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
        val brandIds = brands.withIndex().associate { (i, name) -> name.lowercase() to i + 1 }
        db.insert("brand", 2, brands.mapIndexed { i, name -> listOf(i + 1, name) })

        val signalIds = LinkedHashMap<IrSignal, Int>()
        profiles.forEach { (_, buttons) -> buttons.forEach { signalIds.getOrPut(it.signal) { signalIds.size + 1 } } }
        db.insert("signal", 6, signalIds.map { (signal, id) ->
            when (signal) {
                is IrCode -> listOf(id, signal.protocol.name, signal.address, signal.command, null, null)
                is RawIr -> listOf(id, null, null, null, signal.carrierHz, signal.timings.joinToString(" "))
            }
        })

        db.insert("profile", 7, profiles.mapIndexed { i, (p, _) ->
            // Nothing in the catalog has been tried on real hardware by this project.
            listOf(i + 1, brandIds.getValue(p.brand.lowercase()), p.category.name, p.model, p.source, p.path, VerificationStatus.UNTESTED.name)
        })
        db.insert("command", 5, profiles.flatMapIndexed { i, (_, buttons) ->
            buttons.mapIndexed { position, b -> listOf(i + 1, position, b.key?.name, b.label, signalIds.getValue(b.signal)) }
        })
        db.commit()
        db.autoCommit = true
        db.createStatement().use { it.execute("VACUUM") }
    }
}

private fun Connection.insert(table: String, columns: Int, rows: List<List<Any?>>) {
    prepareStatement("INSERT INTO `$table` VALUES (${List(columns) { "?" }.joinToString()})").use { statement ->
        for (row in rows) {
            row.forEachIndexed { i, value -> statement.setObject(i + 1, value) }
            statement.addBatch()
        }
        statement.executeBatch()
    }
}
