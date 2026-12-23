package dev.jotnar.skald.core.io

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Como writeText, pero o queda el texto nuevo entero o se conserva el anterior: si Android cierra la app a
 * media escritura, el archivo no se queda a medias.
 */
fun File.writeAtomic(text: String) {
    val dir = absoluteFile.parentFile!!.apply { mkdirs() }
    val tmp = File.createTempFile(name, ".tmp", dir)
    try {
        FileOutputStream(tmp).use { it.write(text.toByteArray()); it.fd.sync() }
        Files.move(tmp.toPath(), toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        tmp.delete()
    }
}
