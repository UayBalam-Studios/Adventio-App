package com.uaybalam.adventio.core.log

data class Evt(val name: String, val fields: List<Pair<String, Any?>> = emptyList()) {
    constructor(name: String, vararg fields: Pair<String, Any?>) : this(name, fields.toList())

    fun format(): String = EvtFormat.format(name, *fields.toTypedArray())
}
