package com.arigatolabs.seen1hr.data

import org.json.JSONArray
import org.json.JSONObject

object FirestoreCodec {
    fun decodeDocumentFields(docJson: JSONObject): JSONObject {
        val fields = docJson.optJSONObject("fields") ?: return JSONObject()
        return decodeMapFields(fields)
    }

    fun decodeMapFields(fields: JSONObject): JSONObject {
        val out = JSONObject()
        val keys = fields.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out.put(k, decodeValue(fields.optJSONObject(k)))
        }
        return out
    }

    fun decodeValue(valueObj: JSONObject?): Any {
        if (valueObj == null) return JSONObject.NULL
        return when {
            valueObj.has("stringValue") -> valueObj.optString("stringValue")
            valueObj.has("booleanValue") -> valueObj.optBoolean("booleanValue")
            valueObj.has("integerValue") -> valueObj.optString("integerValue").toLongOrNull() ?: 0L
            valueObj.has("doubleValue") -> valueObj.optDouble("doubleValue")
            valueObj.has("timestampValue") -> valueObj.optString("timestampValue")
            valueObj.has("nullValue") -> JSONObject.NULL
            valueObj.has("mapValue") -> {
                val mapFields = valueObj.optJSONObject("mapValue")?.optJSONObject("fields")
                if (mapFields != null) decodeMapFields(mapFields) else JSONObject()
            }
            valueObj.has("arrayValue") -> {
                val values = valueObj.optJSONObject("arrayValue")?.optJSONArray("values") ?: JSONArray()
                val arr = JSONArray()
                for (i in 0 until values.length()) {
                    arr.put(decodeValue(values.optJSONObject(i)))
                }
                arr
            }
            else -> JSONObject.NULL
        }
    }

    fun encodeDocument(fieldsMap: Map<String, Any?>): JSONObject {
        val fields = JSONObject()
        for ((k, v) in fieldsMap) {
            fields.put(k, encodeValue(v))
        }
        return JSONObject().put("fields", fields)
    }

    fun encodeValue(value: Any?): JSONObject {
        return when (value) {
            null, JSONObject.NULL -> JSONObject().put("nullValue", JSONObject.NULL)
            is Boolean -> JSONObject().put("booleanValue", value)
            is Int -> JSONObject().put("integerValue", value.toString())
            is Long -> JSONObject().put("integerValue", value.toString())
            is Double -> JSONObject().put("doubleValue", value)
            is Float -> JSONObject().put("doubleValue", value.toDouble())
            is String -> JSONObject().put("stringValue", value)
            is JSONObject -> {
                val mapFields = JSONObject()
                val keys = value.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    mapFields.put(key, encodeValue(value.get(key)))
                }
                JSONObject().put("mapValue", JSONObject().put("fields", mapFields))
            }
            is Map<*, *> -> {
                val mapFields = JSONObject()
                for ((k, v) in value) {
                    if (k != null) {
                        mapFields.put(k.toString(), encodeValue(v))
                    }
                }
                JSONObject().put("mapValue", JSONObject().put("fields", mapFields))
            }
            is JSONArray -> {
                val arr = JSONArray()
                for (i in 0 until value.length()) {
                    arr.put(encodeValue(value.get(i)))
                }
                JSONObject().put("arrayValue", JSONObject().put("values", arr))
            }
            is Iterable<*> -> {
                val arr = JSONArray()
                for (item in value) {
                    arr.put(encodeValue(item))
                }
                JSONObject().put("arrayValue", JSONObject().put("values", arr))
            }
            else -> JSONObject().put("stringValue", value.toString())
        }
    }

    fun docIdFromName(fullName: String?): String {
        if (fullName.isNullOrBlank()) return ""
        return fullName.substringAfterLast('/')
    }
}
