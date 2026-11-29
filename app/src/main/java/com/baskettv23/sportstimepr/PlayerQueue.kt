package com.baskettv23.sportstimepr

/** Lista de canales con la que se abre el reproductor, para pasar al anterior o al siguiente. */
object PlayerQueue {
    var channels: List<Channel> = emptyList()
        private set

    fun set(list: List<Channel>) {
        channels = list.toList()
    }
}
