package com.lumen.server.phonedata

import kotlinx.serialization.Serializable

@Serializable
data class PhoneAggregateBucketDto(
	val source: String,
	val dayEpochMs: Long,
	val count: Long,
)

@Serializable
data class PhoneAggregateResponse(
	val buckets: List<PhoneAggregateBucketDto>,
	val sinceEpochMs: Long,
	val untilEpochMs: Long,
)
