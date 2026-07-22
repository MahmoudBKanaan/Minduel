package com.minduel.core.testing
class TestClock(initial:Long=0){var epochMillis=initial;private set;fun advanceBy(value:Long){require(value>=0);epochMillis+=value}}
