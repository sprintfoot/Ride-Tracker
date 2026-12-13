package com.ridehead.wear

import android.content.Context
import com.google.android.gms.wearable.Wearable

object PhoneMessageSender {
    private const val PATH_START = "/ridehead/action/start"
    private const val PATH_PAUSE = "/ridehead/action/pause"
    private const val PATH_RESUME = "/ridehead/action/resume"
    private const val PATH_STOP = "/ridehead/action/stop"

    fun start(context: Context, activityType: String) = send(context, PATH_START, activityType.toByteArray())
    fun pause(context: Context) = send(context, PATH_PAUSE, ByteArray(0))
    fun resume(context: Context) = send(context, PATH_RESUME, ByteArray(0))
    fun stop(context: Context) = send(context, PATH_STOP, ByteArray(0))

    private fun send(context: Context, path: String, payload: ByteArray) {
        val nodeClient = Wearable.getNodeClient(context)
        val messageClient = Wearable.getMessageClient(context)
        nodeClient.connectedNodes.addOnSuccessListener { nodes ->
            nodes.forEach { node ->
                messageClient.sendMessage(node.id, path, payload)
            }
        }
    }
}
