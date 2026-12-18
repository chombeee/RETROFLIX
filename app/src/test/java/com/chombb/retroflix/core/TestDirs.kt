package com.chombb.retroflix.core

import java.io.File
import java.nio.file.Files

fun tempDir(): File = Files.createTempDirectory("rf").toFile().also { it.deleteOnExit() }

fun File.touch(rel: String, content: String = "x"): File =
    File(this, rel).also { it.parentFile.mkdirs(); it.writeText(content) }
