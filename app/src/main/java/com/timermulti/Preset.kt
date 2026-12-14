package com.timermulti

/** Nama bawaan timer. */
const val DEFAULT_NAME = "Pengatur Waktu"

/** Timer yang sering digunakan: durasi dan nama yang bisa diubah. */
data class Preset(val id: Long, val ms: Long, val name: String)
