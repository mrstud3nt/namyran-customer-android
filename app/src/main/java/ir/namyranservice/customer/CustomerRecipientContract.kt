package ir.namyranservice.customer

import ir.namyranservice.customer.domain.ServiceRecipientPolicy
import org.json.JSONObject

/** Production intake/draft mapping shared with the disconnected screen test. */
internal object CustomerRecipientContract {
    fun attach(payload: JSONObject, forOther: Boolean, enabled: Boolean, name: String, mobile: String): Boolean {
        payload.remove("service_recipient")
        if (!forOther) return true
        if (!enabled) return false
        val contact = ServiceRecipientPolicy.contact(name, mobile) ?: return false
        payload.put("service_recipient", JSONObject(contact.requestFields()))
        return true
    }

    fun canSaveAddress(forOther: Boolean): Boolean = !forOther

    fun draftLocation(
        draft: JSONObject, privateLocation: Boolean, city: String, area: String, address: String,
        latitude: String, longitude: String, accuracy: String,
    ): JSONObject {
        draft.remove("service_recipient")
        return draft.put("city", if (privateLocation) "" else city)
            .put("area", if (privateLocation) "" else area)
            .put("address", if (privateLocation) "" else address)
            .put("latitude", if (privateLocation) "" else latitude)
            .put("longitude", if (privateLocation) "" else longitude)
            .put("accuracy", if (privateLocation) "" else accuracy)
    }
}
