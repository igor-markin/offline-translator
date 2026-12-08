package com.markin.tirgum

import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * One file of a Firefox Translations model: the attachment Firefox downloads, its size and SHA-256 as Mozilla publishes
 * them (the same files and sums as Hebrew Live 0.27, read from Remote Settings 06–07.12.2026).
 */
data class PackFile(
    val pair: String, val name: String, val attachment: String, val size: Long, val sha256: String,
    val base: String = Packs.CDN,
) {
    val url: String get() = base + attachment
}

/** A direction's model: «heen» is Hebrew to English. */
data class Pack(val pair: String, val label: String, val version: String, val files: List<PackFile>) {
    val size: Long get() = files.sumOf { it.size }
}

object Packs {
    const val CDN = "https://firefox-settings-attachments.cdn.mozilla.net/main-workspace/translations-models/"

    /** he→en 1.0 tiny: the only Hebrew model Mozilla has (3.0 in the newer registry, the same files). */
    val HEEN = Pack("heen", "Иврит → английский", "1.0 (tiny)", listOf(
        PackFile("heen", "model.bin", "eb972efb-b367-4196-b695-ff7dc92272a6.bin", 17_141_051L, "7291cab3ec483b8cf524da96201fe947dca8c550132be21a06badeb946b5c079"),
        PackFile("heen", "lex.bin", "f565a912-e45d-476c-a94d-c69ec0224b25.bin", 4_636_028L, "427c88732cb93b28d2a947cace79f62aabceb7d6f4438516e85994b14a73b68e"),
        PackFile("heen", "vocab.spm", "b8975592-4c98-4b56-8111-83125b8200d1.spm", 845_177L, "45f5d413b9208c5f24340ab0e20a63604a572784d289baa2d788deea946f79a2"),
    ))

    /** en→ru 3.0 base: Firefox's desktop build (2.0 in the old registry), larger and better than the phone's 3.1. */
    val ENRU = Pack("enru", "Английский → русский", "3.0 (base)", listOf(
        PackFile("enru", "model.bin", "a6257317-71eb-4ca0-83ce-279c77f7b613.bin", 42_992_955L, "0ef9a209c5edc46692750e7505b3695655b1c7c3ec73058b641201ef18c481ce"),
        PackFile("enru", "lex.bin", "bec0fc43-6cb1-4e63-a37f-7f6653fdda77.bin", 2_768_468L, "3587f93c10c1d457f874c2ba7ff4d5e2686fdaf7f3fd179cfefeacab3c6990b9"),
        PackFile("enru", "vocab.spm", "fcd0f93e-defa-4990-9592-370fb368e81d.spm", 904_455L, "56ee63e14e8cb926c394242adc3ed7cc602644c3d33058cff2ce2959d52a6258"),
    ))

    /** Our own model files: GitHub releases of igor-markin/tirgum-models. */
    const val RELEASES = "https://github.com/igor-markin/tirgum-models/releases/download/"

    /**
     * he→en OPUS-MT transformer-big (Helsinki-NLP, CC-BY 4.0), converted for this engine (Tirgum 1.0.5, 08.12): on
     * the news of 07.12 it fixed what tiny broke («escaped a gesture», «Brewers' protests», «was reversed»), 14 times
     * larger and much slower. Its own folder «heenbig»; [Tirgum.dirs] puts it in place of tiny when chosen.
     */
    val HEEN_BIG = Pack("heenbig", "Иврит → английский, большая (OPUS-MT)", "2022-03-13 (big)", listOf(
        PackFile("heenbig", "model.bin", "heen-opus-big-model.bin", 238_948_782L, "bda8b3d537f33969de7bbc032d84da95844b0e050eac75c5ca44224a78566a61", "${RELEASES}models-v3-heen-big/"),
        PackFile("heenbig", "src.spm", "heen-opus-big-src.spm", 1_512_632L, "3e3ef6cc5084bc0acef70d9f737ffbff230035c12d9bf41c350d7c5e6044b766", "${RELEASES}models-v3-heen-big/"),
        PackFile("heenbig", "trg.spm", "heen-opus-big-trg.spm", 1_512_632L, "e18d42745a1a6ff4c71f9b00ca8897c00dad71b17478514067e0c8c3f7ce5639", "${RELEASES}models-v3-heen-big/"),
    ))

    val ALL = listOf(HEEN, ENRU, HEEN_BIG)
}

/** The models in the app's own folder (`models/<pair>/`), downloaded from Mozilla and checked by SHA-256. */
class ModelStore(root: File) {
    val folder: File = File(root, "models").apply { mkdirs() }

    fun dir(pair: String) = File(folder, pair)
    fun file(f: PackFile) = File(dir(f.pair), f.name)
    private fun mark(p: Pack) = File(folder, p.pair + ".verified")

    fun isReady(p: Pack): Boolean = mark(p).isFile && p.files.all { file(it).let { f -> f.isFile && f.length() == it.size } }

    /** The folder of each direction whose model is here. */
    fun dirs(): Map<String, File> = Packs.ALL.filter { isReady(it) }.associate { it.pair to dir(it.pair) }

    /** Downloads the model's files (each resumable and checked) and marks it ready. Throws on failure. */
    fun download(p: Pack, progress: (Long, Long) -> Unit) {
        mark(p).delete()
        var before = 0L
        for (f in p.files) {
            val dest = file(f)
            dest.parentFile!!.mkdirs()
            if (!(dest.isFile && dest.length() == f.size && Downloads.sha256(dest) == f.sha256)) {
                val base = before
                Downloads.fetch(f.url, f.size, f.sha256, dest) { done -> progress(base + done, p.size) }
            }
            before += f.size
            progress(before, p.size)
        }
        mark(p).writeText(p.files.joinToString("\n") { "${it.pair}/${it.name} ${it.sha256}" })
    }
}

/** Resumable, checked downloads. */
object Downloads {
    fun fetch(url: String, size: Long, sha: String, dest: File, progress: (Long) -> Unit) {
        val part = File(dest.parentFile, dest.name + ".part")
        var have = if (part.isFile) part.length() else 0L
        if (have > size) { part.delete(); have = 0 }
        if (have < size) {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                if (have > 0) setRequestProperty("Range", "bytes=$have-")
            }
            val code = connection.responseCode
            if (code != 200 && code != 206) throw IllegalStateException("Сервер ответил $code")
            if (code == 200) have = 0
            connection.inputStream.use { input ->
                FileOutputStream(part, have > 0).use { output ->
                    val buffer = ByteArray(1 shl 16)
                    var last = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        have += read
                        if (have - last > 1L shl 20) { last = have; progress(have) }
                    }
                }
            }
            connection.disconnect()
        }
        if (part.length() != size) throw IllegalStateException("Скачано ${part.length()} из $size байт")
        if (sha256(part) != sha) {
            part.delete()
            throw IllegalStateException("Контрольная сумма не совпала, файл удалён")
        }
        dest.delete()
        if (!part.renameTo(dest)) throw IllegalStateException("Не удалось переименовать файл")
    }

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        RandomAccessFile(f, "r").use { raf ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                val read = raf.read(buffer)
                if (read < 0) break
                md.update(buffer, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
