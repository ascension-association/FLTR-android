package org.ascensionassociation.fltr.data

/**
 * From FLTR 0.6.0, the token in the pairing QR code only pairs a phone: the
 * app trades it, on the home network, for a token of the phone's own, which
 * a parent can later remove without unpairing the other phones.
 */
object PhoneToken {
    /**
     * [pairing] with this phone's own token: as it is if it has one, or
     * traded for one now. With an appliance from before FLTR 0.6.0 (404), it
     * stays as it is. Throws [ApiException] for anything else.
     */
    suspend fun ensure(pairing: Pairing, name: String, api: FltrApi = FltrApi(pairing)): Pairing {
        if (pairing.phoneId != null) return pairing
        val own = try {
            api.pairPhone(name.take(64))
        } catch (e: ApiException.NotFound) {
            return pairing
        }
        return pairing.copy(token = own.token, phoneId = own.id)
    }
}
