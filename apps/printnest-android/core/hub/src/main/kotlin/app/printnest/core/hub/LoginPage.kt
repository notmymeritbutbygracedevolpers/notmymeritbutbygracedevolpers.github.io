package app.printnest.core.hub

import app.printnest.core.design.Bag
import app.printnest.core.design.Json

/** The form for signing in, as it stands on a page right now. */
data class LoginForm(val there: Boolean, val user: String = "", val password: String = "", val address: String = "") {
    val isEmpty: Boolean get() = user.isEmpty() && password.isEmpty()
    val isFull: Boolean get() = password.isNotEmpty()
}

/**
 * Finds the fields for signing in on a page, so that the login is typed only once. The scripts look at two fields and at
 * nothing else. They never press a button: signing in is always done by the user.
 */
object LoginPage {
    /** Finds the visible field for the password, and the last visible field for a name before it. Frames of the same site are searched too. */
    private const val FIND = """
      var docs = [document];
      document.querySelectorAll('iframe,frame').forEach(function (f) { try { if (f.contentDocument) docs.push(f.contentDocument); } catch (e) { } });
      var seen = function (e) { var r = e.getBoundingClientRect(); return r.width > 4 && r.height > 4 && !e.disabled && getComputedStyle(e).visibility !== 'hidden'; };
      var pass = null, user = null;
      docs.forEach(function (d) {
        if (pass) return;
        var fields = [].filter.call(d.querySelectorAll('input'), seen);
        fields.forEach(function (e, i) {
          if (pass || e.type !== 'password') return;
          pass = e;
          for (var k = i - 1; k >= 0 && !user; k--) if (/^(text|email|tel|number|)$/.test(fields[k].type) && !/captcha|otp|code/i.test(fields[k].name + ' ' + fields[k].id + ' ' + fields[k].placeholder)) user = fields[k];
        });
      });
    """

    /** Says whether there is such a form, and what stands in it. */
    const val LOOK: String = "(function () { $FIND return JSON.stringify(pass ? { there: true, user: user ? user.value : '', password: pass.value, address: location.href } : { there: false, address: location.href }); })()"

    /** Writes a login into the empty form, but only on the computer [host] and only over a safe connection. */
    fun fill(host: String, user: String, password: String): String {
        require(host.isNotEmpty()) { "A login belongs to one computer" }
        fun text(t: String) = Json.write(mapOf("t" to t)).let { "($it).t" }
        return """(function () {
          if (location.protocol !== 'https:' || location.hostname.toLowerCase() !== ${text(host)}) return 'elsewhere';
          $FIND
          if (!pass || pass.value) return 'no';
          var write = function (e, v) {
            var own = Object.getOwnPropertyDescriptor(e.ownerDocument.defaultView.HTMLInputElement.prototype, 'value');
            own.set.call(e, v);
            e.dispatchEvent(new Event('input', { bubbles: true }));
            e.dispatchEvent(new Event('change', { bubbles: true }));
          };
          if (user && !user.value) write(user, ${text(user)});
          write(pass, ${text(password)});
          return 'filled';
        })()"""
    }

    /** The answer of [LOOK]. Android wraps it into quotes once more. */
    fun read(answer: String?): LoginForm? {
        val text = answer?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
        val bag = Bag.of(if (text.startsWith("\"")) Bag.of("{\"t\":$text}")?.text("t").orEmpty() else text) ?: return null
        return LoginForm(bag.flag("there"), bag.text("user"), bag.text("password"), bag.text("address"))
    }

    /**
     * What was typed so far, looked at every moment. Some portals turn the password into a long code just before they
     * send it, in the same field. Such a code is of no use the next time, so the words that were typed before it count.
     */
    fun typed(before: LoginForm?, now: LoginForm): LoginForm? = when {
        !now.there || !now.isFull -> before
        isCode(now.password) && before != null && before.isFull -> before
        isCode(now.password) -> null
        // A name is often emptied or changed in the last moment as well.
        now.user.isEmpty() && before != null && before.password == now.password -> before
        else -> now
    }

    /** True for a checksum or something encrypted, which nobody types by hand. */
    private fun isCode(text: String): Boolean = text.length >= 32 && (Regex("[0-9a-fA-F]+").matches(text) || Regex("[A-Za-z0-9+/_-]{40,}={0,2}").matches(text))
}
