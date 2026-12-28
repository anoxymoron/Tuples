package com.anoxymoron.tuples.core.multiplayer

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object MultiplayerJson {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    fun encodeClient(message: ClientMessage): String =
        json.encodeToString(ClientMessage.serializer(), message)

    fun decodeClient(raw: String): ClientMessage =
        json.decodeFromString(ClientMessage.serializer(), raw)

    fun encodeServer(message: ServerMessage): String =
        json.encodeToString(ServerMessage.serializer(), message)

    fun decodeServer(raw: String): ServerMessage =
        json.decodeFromString(ServerMessage.serializer(), raw)
}

@Serializable
sealed interface ClientMessage {
    val clientId: String

    @Serializable
    @SerialName("join")
    data class JoinRoom(
        override val clientId: String,
        val playerName: String,
    ) : ClientMessage

    @Serializable
    @SerialName("rename")
    data class UpdatePlayerName(
        override val clientId: String,
        val playerName: String,
    ) : ClientMessage

    @Serializable
    @SerialName("buzz")
    data class PressBuzzer(
        override val clientId: String,
    ) : ClientMessage

    @Serializable
    @SerialName("toggle_card")
    data class ToggleClaimCard(
        override val clientId: String,
        val cardId: Int,
    ) : ClientMessage

    @Serializable
    @SerialName("submit_set")
    data class SubmitDirectSet(
        override val clientId: String,
        val cardIds: List<Int>,
    ) : ClientMessage

    @Serializable
    @SerialName("pause")
    data class RequestPause(
        override val clientId: String,
    ) : ClientMessage

    @Serializable
    @SerialName("resume")
    data class RequestResume(
        override val clientId: String,
    ) : ClientMessage

    @Serializable
    @SerialName("leave")
    data class LeaveRoom(
        override val clientId: String,
    ) : ClientMessage
}

@Serializable
sealed interface ServerMessage {
    @Serializable
    @SerialName("welcome")
    data class Welcome(
        val assignedPlayerId: Int,
        val snapshot: RoomSnapshot,
    ) : ServerMessage

    @Serializable
    @SerialName("state")
    data class RoomStateUpdate(
        val snapshot: RoomSnapshot,
    ) : ServerMessage

    @Serializable
    @SerialName("error")
    data class RoomError(
        val message: String,
    ) : ServerMessage

    @Serializable
    @SerialName("closed")
    data class RoomClosed(
        val reason: String,
    ) : ServerMessage
}
