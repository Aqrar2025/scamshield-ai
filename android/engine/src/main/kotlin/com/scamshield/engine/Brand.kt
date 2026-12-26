package com.scamshield.engine

import kotlinx.serialization.Serializable

@Serializable data class Brand(val name: String, val tokens: List<String>, val domains: List<String>)
