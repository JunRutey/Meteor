package com.meteor.memory.feature.media

/**
 * `m:ss`, or `h:mm:ss` for anything an hour or longer (ADR-078).
 *
 * The album tile, the picker's audio row and the audio player all print the same
 * duration, so the rule lives in one place instead of being copied per module
 * (the album used to carry its own private copy of this exact function).
 */
fun formatMediaDuration(durationMs: Long?): String = MediaImportLogic.formatDuration(durationMs)
