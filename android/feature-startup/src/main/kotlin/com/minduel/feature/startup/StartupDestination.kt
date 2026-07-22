package com.minduel.feature.startup
enum class StartupDestination{LANGUAGE_SELECTION,AUTHENTICATION};object StartupPolicy{fun destination(selected:Boolean)=if(selected) StartupDestination.AUTHENTICATION else StartupDestination.LANGUAGE_SELECTION}
