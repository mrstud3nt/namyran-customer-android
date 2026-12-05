package ir.namyranservice.customer

import org.json.JSONObject

internal data class TrackingEstimate(val id:Long,val total:String,val description:String)
private const val COST_ROUTE="/namyran-service/v1/cost/decision"
private fun JSONObject.validString(key:String):String = (opt(key) as? String).orEmpty()
internal fun trackingEstimate(config:JSONObject?, tracking:JSONObject?):TrackingEstimate? {
    if(config?.optJSONObject("customerMobile")?.optJSONObject("features")?.opt("versioned_cost_decision")!=true)return null
    val request=tracking?.optJSONObject("request")?:return null
    if(request.opt("customer_authenticated")!=true || request.validString("status") in setOf("closed","cancelled","completed"))return null
    val cost=request.optJSONObject("cost")?:return null
    if(cost.opt("can_decide")!=true || cost.validString("status")!="approved")return null
    val id=when(val value=cost.opt("id")) { is Int -> value.toLong(); is Long -> value; else -> return null }
    val total=cost.validString("total_label")
    if(id<1 || total.isBlank())return null
    if(tracking.optJSONObject("customer_action_tokens")?.validString(COST_ROUTE).isNullOrBlank())return null
    return TrackingEstimate(id,total,cost.validString("description").take(600))
}
internal fun estimateDecisionPayload(tracking:JSONObject, estimateId:Long, approve:Boolean, note:String, client:String, ownerToken:String):JSONObject? {
    val session=tracking.validString("tracking_session_token")
    val action=tracking.optJSONObject("customer_action_tokens")?.validString(COST_ROUTE).orEmpty()
    if(estimateId<1 || client.isBlank() || ownerToken.isBlank() || session.isBlank() || action.isBlank() ||
        (!approve && note.trim().length !in 3..300))return null
    return JSONObject().put("native_cost_decision",true).put("estimate_id",estimateId)
        .put("decision",if(approve) "approve" else "review").put("note",if(approve) "" else note.trim())
        .put("session_token",session).put("client_id",client).put("action_token",action).put("verification_token",ownerToken)
}
