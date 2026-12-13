package io.github.alokdebnath.parlo.feature.onboarding

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** The first-run setup, shown once on a fresh install. */
@Serializable
data object OnboardingKey : NavKey
