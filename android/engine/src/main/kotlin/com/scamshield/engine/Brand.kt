package com.scamshield.engine

import kotlinx.serialization.Serializable

@Serializable data class Brand(val name: String, val tokens: List<String>, val domains: List<String>, /** What a link to the real address says about the message around it: sender, store, own, or nothing. */ val trust: String = "")
