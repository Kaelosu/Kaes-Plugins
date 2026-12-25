package haven.plugins;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * An XML file as the text it is: what isn't changed stays as it was written, with its comments, spaces and order. (The
 * Java way of reading and writing XML would write every line of somebody's hand-made file anew.) Enough of XML for
 * radar.xml: tags, attributes, comments.
 */
final class RadarXml {
    /** A piece of the file: text between tags (and comments), or a tag. */
    private static final class Piece {
        String raw;
        Node opens, closes;

        Piece(String raw) { this.raw = raw; }
    }

    static final class Node {
        final String name;
        final Map<String, String> attrs = new LinkedHashMap<String, String>();
        Node parent;
        final List<Node> kids = new ArrayList<Node>();
        private Piece open, close;

        private Node(String name) { this.name = name; }

        String get(String k) {
            String v = attrs.get(k);
            return v == null ? null : v.trim();
        }
    }

    private final List<Piece> pieces = new ArrayList<Piece>();
    private final String eol;
    Node root;

    RadarXml(String s) {
        eol = s.contains("\r\n") ? "\r\n" : "\n";
        Node at = null;
        int i = 0, from = 0;
        while (i < s.length()) {
            if (s.charAt(i) != '<') {
                i++;
                continue;
            }
            if (s.startsWith("<!--", i)) {
                i = after(s, "-->", i);
                continue;
            }
            if (s.startsWith("<?", i) || s.startsWith("<!", i)) {
                i = after(s, ">", i);
                continue;
            }
            int end = i + 1;
            for (char q = 0; end < s.length(); end++) {
                char c = s.charAt(end);
                if (q != 0) {
                    if (c == q)
                        q = 0;
                } else if (c == '"' || c == '\'')
                    q = c;
                else if (c == '>')
                    break;
            }
            if (end >= s.length())
                throw new IllegalArgumentException("a tag isn't closed: " + s.substring(i, Math.min(s.length(), i + 60)));
            if (from < i)
                pieces.add(new Piece(s.substring(from, i)));
            Piece p = new Piece(s.substring(i, end + 1));
            pieces.add(p);
            from = i = end + 1;
            if (p.raw.startsWith("</")) {
                String n = p.raw.substring(2, p.raw.length() - 1).trim();
                if (at == null || !at.name.equals(n))
                    throw new IllegalArgumentException("</" + n + "> closes nothing");
                at.close = p;
                p.closes = at;
                at = at.parent;
                continue;
            }
            Node n = tag(p.raw);
            n.open = p;
            p.opens = n;
            n.parent = at;
            if (at != null)
                at.kids.add(n);
            else if (root == null)
                root = n;
            else
                throw new IllegalArgumentException("more than one thing in the file");
            if (!p.raw.endsWith("/>"))
                at = n;
        }
        if (from < s.length())
            pieces.add(new Piece(s.substring(from)));
        if (root == null || at != null)
            throw new IllegalArgumentException(root == null ? "nothing in the file" : "<" + at.name + "> isn't closed");
    }

    private static int after(String s, String what, int from) {
        int i = s.indexOf(what, from);
        if (i < 0)
            throw new IllegalArgumentException("no " + what);
        return i + what.length();
    }

    private static Node tag(String s) {
        int e = s.length() - (s.endsWith("/>") ? 2 : 1), i = 1;
        while (i < e && !Character.isWhitespace(s.charAt(i)))
            i++;
        Node n = new Node(s.substring(1, i));
        while (true) {
            while (i < e && Character.isWhitespace(s.charAt(i)))
                i++;
            if (i >= e)
                return n;
            int q = s.indexOf('=', i);
            if (q < 0 || q >= e)
                throw new IllegalArgumentException("in " + s);
            String k = s.substring(i, q).trim();
            i = q + 1;
            while (i < e && Character.isWhitespace(s.charAt(i)))
                i++;
            char c = i < e ? s.charAt(i) : 0;
            int z = c == '"' || c == '\'' ? s.indexOf(c, i + 1) : -1;
            if (z < 0 || z >= e)
                throw new IllegalArgumentException("in " + s);
            n.attrs.put(k, plain(s.substring(i + 1, z)));
            i = z + 1;
        }
    }

    private static String plain(String s) {
        return s.indexOf('&') < 0 ? s : s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&amp;", "&");
    }

    static String safe(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray())
            b.append(c == '&' ? "&amp;" : c == '<' ? "&lt;" : c == '>' ? "&gt;" : c == '"' ? "&quot;" : c < 32 ? " " : c > 126 ? "&#" + (int) c + ";" : "" + c);
        return b.toString();
    }

    private static String write(Node n, boolean alone) {
        StringBuilder b = new StringBuilder("<").append(n.name);
        for (Map.Entry<String, String> e : n.attrs.entrySet())
            b.append(' ').append(e.getKey()).append("=\"").append(safe(e.getValue())).append('"');
        return b.append(alone ? " />" : ">").toString();
    }

    /** Null takes the attribute away. */
    void set(Node n, String k, String v) {
        if (v == null ? !n.attrs.containsKey(k) : v.equals(n.attrs.get(k)))
            return;
        if (v == null)
            n.attrs.remove(k);
        else
            n.attrs.put(k, v);
        n.open.raw = write(n, n.close == null);
    }

    /** Where a tag's line starts: what is before it in the line. */
    private String indent(Node n) {
        int i = pieces.indexOf(n.open);
        String s = i > 0 ? pieces.get(i - 1).raw : "";
        String t = s.substring(s.lastIndexOf('\n') + 1);
        return t.trim().isEmpty() ? t : "";
    }

    Node add(Node in, String name, String... attrs) {
        Node n = new Node(name);
        for (int i = 0; i + 1 < attrs.length; i += 2)
            if (attrs[i + 1] != null)
                n.attrs.put(attrs[i], attrs[i + 1]);
        String own = indent(in), deep = in.kids.isEmpty() ? own + "\t" : indent(in.kids.get(in.kids.size() - 1));
        n.open = new Piece(write(n, true));
        n.open.opens = n;
        n.parent = in;
        if (in.close == null) {
            in.close = new Piece("</" + in.name + ">");
            in.close.closes = in;
            in.open.raw = write(in, false);
            pieces.add(pieces.indexOf(in.open) + 1, in.close);
        }
        int at;
        if (!in.kids.isEmpty()) {
            Node last = in.kids.get(in.kids.size() - 1);
            at = pieces.indexOf(last.close == null ? last.open : last.close) + 1;
            pieces.add(at++, new Piece(eol + deep));
            pieces.add(at, n.open);
        } else {
            at = pieces.indexOf(in.open) + 1;
            pieces.add(at++, new Piece(eol + deep));
            pieces.add(at++, n.open);
            /* the closing tag on a line of its own */
            if (pieces.get(at) == in.close)
                pieces.add(at, new Piece(eol + own));
        }
        in.kids.add(n);
        return n;
    }

    void remove(Node n) {
        int a = pieces.indexOf(n.open), b = n.close == null ? a : pieces.indexOf(n.close);
        for (int i = b; i >= a; i--)
            pieces.remove(i);
        /* its line with it, if there was nothing else on it */
        if (a > 0 && pieces.get(a - 1).opens == null && pieces.get(a - 1).closes == null) {
            Piece p = pieces.get(a - 1);
            int l = p.raw.lastIndexOf('\n');
            String next = a < pieces.size() ? pieces.get(a).raw : "";
            if (l >= 0 && p.raw.substring(l).trim().isEmpty() && (next.isEmpty() || next.startsWith("\n") || next.startsWith("\r")))
                p.raw = p.raw.substring(0, l > 0 && p.raw.charAt(l - 1) == '\r' ? l - 1 : l);
        }
        if (n.parent != null)
            n.parent.kids.remove(n);
    }

    public String toString() {
        StringBuilder b = new StringBuilder();
        for (Piece p : pieces)
            b.append(p.raw);
        return b.toString();
    }
}
