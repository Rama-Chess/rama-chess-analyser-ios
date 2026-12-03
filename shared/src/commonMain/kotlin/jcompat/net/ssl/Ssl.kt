// Look-alike of javax.net.ssl.SSLException, so the app's catch clauses keep their meaning.
package jcompat.net.ssl

import jcompat.io.IOException

class SSLException(message: String? = null) : IOException(message)
