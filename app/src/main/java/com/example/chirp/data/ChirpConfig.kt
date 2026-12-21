package com.example.chirp.data

/**
 * Matches chirp-extension/config.js — points the Android app at the exact same
 * Supabase project so accounts, sessions, groups, Nuke Mode, and usage stay in sync.
 */
object ChirpConfig {
    const val SUPABASE_URL = "https://lmmluerzztmtqbvfndwc.supabase.co"
    const val SUPABASE_ANON_KEY =
        "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImxtbWx1ZXJ6enRtdHFidmZuZHdjIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTc2ODc2NDIsImV4cCI6MjExMzI2MzY0Mn0.chjy6zKOYWyOYRQzZDy48GQMVXU9JpkwdBqTUBJdc5E"
    const val ALLOW_GUEST = false
    const val DEV_OVERRIDE = false
    const val EMERGENCY_PER_WEEK = 3
    const val DEFAULT_NUKE_HOURS = 24
}
