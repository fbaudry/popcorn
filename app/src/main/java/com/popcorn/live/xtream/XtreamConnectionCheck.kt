package com.popcorn.live.xtream

import kotlinx.serialization.SerializationException
import java.io.IOException
import java.io.InterruptedIOException
import javax.net.ssl.SSLException

internal class XtreamConnectionException(
    message: String,
    val canTryNextPortal: Boolean = false,
) : Exception(message)

internal suspend fun verifyXtreamAccount(fetchAccount: suspend () -> XtreamAccountResponseDto) {
    val account = try {
        fetchAccount().userInfo
    } catch (failure: XtreamHttpException) {
        val message = when (failure.code) {
            in 300..399 -> "Le serveur a demandé une redirection non autorisée."
            401 -> "Le serveur Xtream a refusé la connexion."
            403, 512 -> "Serveur indisponible (HTTP ${failure.code}). Réessaie plus tard."
            else -> "Le serveur Xtream a renvoyé une erreur (HTTP ${failure.code})."
        }
        throw XtreamConnectionException(
            message,
            canTryNextPortal = failure.code in 500..599 || failure.code in listOf(401, 403, 404, 408),
        )
    } catch (_: InterruptedIOException) {
        throw XtreamConnectionException("Le serveur a mis trop de temps à répondre. Réessaie.", canTryNextPortal = true)
    } catch (failure: IOException) {
        throw XtreamConnectionException(
            "Impossible de joindre le serveur Xtream. Vérifie l’adresse et ta connexion.",
            canTryNextPortal = failure !is SSLException,
        )
    } catch (_: SerializationException) {
        null
    } ?: throw XtreamConnectionException("Le serveur n’a pas renvoyé de réponse Xtream valide.", canTryNextPortal = true)

    val inactive = account.status.isNotBlank() && !account.status.trim().equals("Active", ignoreCase = true)
    if (account.auth != 1) {
        throw XtreamConnectionException("Identifiant ou mot de passe Xtream refusé.", canTryNextPortal = !inactive)
    }
    if (inactive) {
        throw XtreamConnectionException("Le compte Xtream est inactif. Vérifie ton abonnement.")
    }
}
