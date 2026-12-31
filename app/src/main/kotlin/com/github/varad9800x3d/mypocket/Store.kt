package com.github.varad9800x3d.mypocket

import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Why a request was turned down: an HTTP status and a sentence for the screen. */
class Refused(val status: Int, message: String) : Exception(message)

const val MAX_PICTURE = 2 shl 20 // the screen shrinks pictures to far less than this

private val pictureName = Regex("[0-9a-f]{32}\\.(jpg|png|webp)")

fun isPictureName(name: String) = pictureName.matches(name)

/** Reads a JSON object, or null if the text is not exactly one. */
fun parseObject(text: String): JSONObject? = try {
    val reader = JSONTokener(text)
    val value = reader.nextValue()
    if (value is JSONObject && reader.nextClean() == '\u0000') value else null
} catch (e: JSONException) {
    null
}

/** Goes by the first bytes of a picture, not by what its sender says it is. */
fun pictureKind(b: ByteArray): String? {
    fun has(at: Int, text: String) = b.size >= at + text.length && text.indices.all { b[at + it] == text[it].code.toByte() }
    return when {
        has(0, "\u00ff\u00d8\u00ff") -> ".jpg"
        has(0, "\u0089PNG\r\n\u001a\n") -> ".png"
        has(0, "RIFF") && has(8, "WEBPVP") -> ".webp"
        else -> null
    }
}

/**
 * Everything My Pocket keeps: data.json and one small file for each picture,
 * in the app's private folder. A picture is named after its contents, so the
 * data file stays small and quick to save.
 */
class Store(dir: File) {
    private val data = File(dir, "data.json")
    private val spare = File(dir, "data.json.bak")
    private val temp = File(dir, "data.json.tmp")
    private val pictures = File(dir, "pictures")

    init {
        dir.mkdirs()
    }

    private fun load(): JSONObject {
        if (!data.exists()) return JSONObject().put("rev", 0)
        return parseObject(data.readText())
            ?: throw Refused(500, "the data file is damaged (a previous copy is in data.json.bak)")
    }

    @Synchronized
    fun read(): String = load().toString()

    /** Saves what the screen sends, if it was made from the newest copy. Returns the new revision. */
    @Synchronized
    fun save(text: String): Long {
        val have = load().optLong("rev", 0)
        val next = parseObject(text) ?: throw Refused(400, "bad data")
        if (next.optLong("rev", 0) != have) throw Refused(409, "out of date")
        write(next.put("rev", have + 1))
        return have + 1
    }

    private fun write(doc: JSONObject) {
        if (data.exists()) data.copyTo(spare, overwrite = true)
        writeThrough(temp, data, doc.toString(2).toByteArray())
    }

    /** Writes through a temporary file, so that a crash cannot leave half a file. */
    private fun writeThrough(part: File, target: File, bytes: ByteArray) {
        FileOutputStream(part).use {
            it.write(bytes)
            it.fd.sync()
        }
        Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    /** Keeps an uploaded picture and returns the name it was given. */
    fun addPicture(bytes: ByteArray): String {
        if (bytes.size > MAX_PICTURE) throw Refused(413, "That picture is too large.")
        val kind = pictureKind(bytes) ?: throw Refused(415, "Only JPG, PNG and WebP pictures can be kept.")
        val name = MessageDigest.getInstance("SHA-256").digest(bytes).take(16).joinToString("") { "%02x".format(it) } + kind
        try {
            writePicture(name, bytes)
        } catch (e: IOException) {
            throw Refused(500, "The picture could not be saved: ${e.message}")
        }
        return name
    }

    @Synchronized
    fun writePicture(name: String, bytes: ByteArray) {
        pictures.mkdirs()
        writeThrough(File(pictures, "$name.tmp"), File(pictures, name), bytes)
    }

    fun picture(name: String): ByteArray? =
        if (isPictureName(name)) File(pictures, name).takeIf { it.isFile }?.readBytes() else null

    /**
     * Deletes pictures that no item uses any more. It runs when the app starts,
     * when there is nothing left to undo, and does nothing if unsure.
     */
    @Synchronized
    fun cleanPictures() {
        val used = HashSet<String>()
        for (file in listOf(data, spare)) {
            if (file == spare && !file.exists()) continue
            // Missing or damaged data: keep every picture.
            val doc = (if (file.isFile) parseObject(file.readText()) else null) ?: return
            if (doc.isNull("items")) continue
            val items = doc.optJSONArray("items") ?: return
            for (i in 0 until items.length()) items.optJSONObject(i)?.let { used.add(it.optString("img")) }
        }
        val dayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000
        for (f in pictures.listFiles().orEmpty()) {
            if (isPictureName(f.name) && f.name !in used && f.lastModified() < dayAgo) f.delete()
        }
    }

    /**
     * Removes the saved data, its spare copies and the pictures, then writes an
     * empty data file with a higher revision, so that a screen still showing the
     * old data cannot save it back. Only files this app made are removed.
     */
    @Synchronized
    fun deleteEverything() {
        val rev = try {
            load().optLong("rev", 0) + 1
        } catch (e: Refused) {
            System.currentTimeMillis() / 1000 // the old file cannot be read
        }
        val doomed = mutableListOf(data, spare, temp)
        pictures.listFiles()?.filterTo(doomed) { isPictureName(it.name.removeSuffix(".tmp")) }
        for (f in doomed) {
            if (f.exists() && !f.delete()) throw IOException("could not delete ${f.name}")
        }
        pictures.delete() // only works once it is empty
        write(JSONObject().put("rev", rev))
    }
}
