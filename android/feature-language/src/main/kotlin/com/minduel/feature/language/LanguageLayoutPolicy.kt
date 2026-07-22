package com.minduel.feature.language
import com.minduel.core.model.ContentLanguage
enum class ContentDirection{LTR,RTL};object LanguageLayoutPolicy{fun direction(value:ContentLanguage)=if(value==ContentLanguage.ARABIC) ContentDirection.RTL else ContentDirection.LTR}
