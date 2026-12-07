package com.popcorn.live.xtream

import kotlinx.serialization.SerializationException
import java.io.IOException

internal class XtreamConnectionException(message: String) : Exception(message)

internal suspend fun verifyXtreamAccount(fetchAccount: suspend () -> XtreamAccountResponseDto) {
    val account = try {
        fetchAccount().userInfo
    } catch (failure: XtreamHttpException) {
        val message = when (failure.code) {
            401, 403 -> "Le serveur Xtream a refusé la connexion."
            else -> "Le serveur Xtream a renvoyé une erreur (HTTP ${failure.code})."
        }
        throw XtreamConnectionException(message)
    } catch (_: IOException) {
        throw XtreamConnectionException("Impossible de joindre le serveur Xtream. Vérifie l’adresse et ta connexion.")
    } catch (_: SerializationException) {
        throw XtreamConnectionException("Le serveur n’a pas renvoyé de réponse Xtream valide.")
    } ?: throw XtreamConnectionException("Le serveur n’a pas renvoyé de réponse Xtream valide.")

    if (account.auth != 1) {
        throw XtreamConnectionException("Identifiant ou mot de passe Xtream refusé.")
    }
    if (account.status.isNotBlank() && !account.status.trim().equals("Active", ignoreCase = true)) {
        throw XtreamConnectionException("Le compte Xtream est inactif. Vérifie ton abonnement.")
    }
}
