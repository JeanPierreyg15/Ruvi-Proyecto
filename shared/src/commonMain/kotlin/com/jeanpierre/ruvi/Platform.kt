package com.jeanpierre.ruvi

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform