package com.minduel.core.security
object SensitiveValuePolicy { const val AndroidKeystoreProvider="AndroidKeyStore"; fun redact(value:String?)=if(value.isNullOrEmpty()) "<empty>" else "<redacted>" }
