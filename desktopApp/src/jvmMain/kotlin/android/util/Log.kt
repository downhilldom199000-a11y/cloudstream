package android.util

/**
 * Desktop logging bridge for the common android.util.Log calls used by CloudStream providers.
 */
object Log {
    private fun write(level: String, tag: String, message: String, error: Throwable? = null): Int {
        val line = "[$level/$tag] $message"
        if (level == "E" || level == "W") System.err.println(line) else System.out.println(line)
        error?.printStackTrace(if (level == "E" || level == "W") System.err else System.out)
        return message.length
    }

    @JvmStatic fun v(tag: String, message: String): Int = write("V", tag, message)
    @JvmStatic fun d(tag: String, message: String): Int = write("D", tag, message)
    @JvmStatic fun i(tag: String, message: String): Int = write("I", tag, message)
    @JvmStatic fun w(tag: String, message: String): Int = write("W", tag, message)
    @JvmStatic fun w(tag: String, message: String, error: Throwable): Int = write("W", tag, message, error)
    @JvmStatic fun e(tag: String, message: String): Int = write("E", tag, message)
    @JvmStatic fun e(tag: String, message: String, error: Throwable): Int = write("E", tag, message, error)
    @JvmStatic fun getStackTraceString(error: Throwable): String =
        error.stackTraceToString()
}
