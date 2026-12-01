package com.example.kilo

/**
 * Type alias for the canonical SongItemClean from core-companion module.
 * This allows the app module to use SongItemClean without package qualification
 * while ensuring it refers to the single source of truth in core-companion.
 */
typealias SongItemClean = com.example.kilo.companion.SongItemClean
