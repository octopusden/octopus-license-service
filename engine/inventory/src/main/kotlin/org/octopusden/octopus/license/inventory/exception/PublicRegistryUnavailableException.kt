package org.octopusden.octopus.license.inventory.exception

/**
 * [source] could not answer: a network error, a timeout, a rate limit or a server error. Never
 * leaves the inventory: the package it was asked about stays as it was (public sources design, D6).
 */
internal class PublicRegistryUnavailableException(
    val source: String,
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
