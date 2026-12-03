package com.gptkisayol.launcher;
public class LinkPolicyTest {
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        check(LinkPolicy.validate("https://chatgpt.com/c/abc") != null);
        check(LinkPolicy.validate("https://chat.openai.com/c/abc") != null);
        check(LinkPolicy.validate("https://chatgpt.com.evil.example/c/abc") == null);
        check(LinkPolicy.validate("https://chatgpt.com@evil.example/") == null);
        check(LinkPolicy.validate("https://evil@chatgpt.com/") == null);
        check(LinkPolicy.validate("https://chatgpt.com:443/") == null);
        check(LinkPolicy.validate("http://chatgpt.com/") == null);
        check(LinkPolicy.validate("javascript:alert(1)") == null);
        check("https://chatgpt.com/c/abc".equals(LinkPolicy.extract("Sohbet: https://chatgpt.com/c/abc.")));
        check("chat".equals(LinkPolicy.kind("https://chatgpt.com/g/g-p-abc/c/xyz")));
        check("project".equals(LinkPolicy.kind("https://chatgpt.com/g/g-p-abc/project")));
        check("Tıp/Dahiliye".equals(LinkPolicy.normalizeFolder(" / Tıp // Dahiliye / ")));
        System.out.println("12 checks passed");
    }
}
