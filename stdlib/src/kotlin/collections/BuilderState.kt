@file:Suppress("NOTHING_TO_INLINE")
package kotlin.collections

// Hook points for targets with a distinct build phase.
@PublishedApi internal inline fun <B> startBuilding(value: B): B = value
@PublishedApi internal inline fun <B> finishBuilding(value: B): B = value
