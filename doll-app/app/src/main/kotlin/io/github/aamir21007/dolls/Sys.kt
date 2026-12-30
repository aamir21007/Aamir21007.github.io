package io.github.aamir21007.dolls

import android.content.Context

/** A part of the phone that every phone has. */
inline fun <reified T : Any> Context.sys(): T = getSystemService(T::class.java)!!
