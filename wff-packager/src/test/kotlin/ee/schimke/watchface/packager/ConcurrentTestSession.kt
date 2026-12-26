package ee.schimke.watchface.packager

import de.infix.testBalloon.framework.core.TestCompartment
import de.infix.testBalloon.framework.core.TestSession

/** Runs this module's suites side by side: none of them shares files or changes global state. */
class ConcurrentTestSession : TestSession(defaultCompartment = { TestCompartment.Concurrent })
