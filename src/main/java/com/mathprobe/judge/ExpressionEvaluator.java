package com.mathprobe.judge;

import java.util.OptionalDouble;

/**
 * 轻量数学表达式求值器（递归下降）。
 *
 * <p>填空题判定不靠"字符串相等"，而是把学生输入与标准答案都解析成数值再比较：<br>
 * {@code 0.75}、{@code 3/4}、{@code 6/8} 等价；{@code √3/2}、{@code 0.866} 近似等价。<br>
 * 支持 + - * / ^ 括号、一元正负号、π、√、sqrt、abs，以及 2√3、2(1+2)、3√2 这类隐式乘法。
 * 解析失败返回空，由上层退回字符串比较。</p>
 *
 * @author mathprobe
 */
public final class ExpressionEvaluator {

    /** 相对误差容限。 */
    private static final double RELATIVE_EPS = 1e-6;

    private final String src;
    private int pos;

    private ExpressionEvaluator(String src) {
        this.src = src;
    }

    /**
     * 求值。
     *
     * @param expression 表达式文本
     * @return 数值，无法解析时为空
     */
    public static OptionalDouble evaluate(String expression) {
        if (expression == null || expression.isBlank()) {
            return OptionalDouble.empty();
        }
        try {
            ExpressionEvaluator parser = new ExpressionEvaluator(expression);
            double value = parser.parseAdditive();
            parser.skipSpaces();
            if (parser.pos < parser.src.length()) {
                return OptionalDouble.empty();
            }
            if (!Double.isFinite(value)) {
                return OptionalDouble.empty();
            }
            return OptionalDouble.of(value);
        } catch (RuntimeException ex) {
            return OptionalDouble.empty();
        }
    }

    /**
     * 两个数值是否等价。
     *
     * @param left  左值
     * @param right 右值
     * @return 是否等价
     */
    public static boolean closeEnough(double left, double right) {
        double scale = Math.max(1.0, Math.max(Math.abs(left), Math.abs(right)));
        return Math.abs(left - right) <= RELATIVE_EPS * scale;
    }

    private double parseAdditive() {
        double value = parseTerm();
        while (true) {
            skipSpaces();
            if (match('+')) {
                value += parseTerm();
            } else if (match('-')) {
                value -= parseTerm();
            } else {
                return value;
            }
        }
    }

    private double parseTerm() {
        double value = parseUnary();
        while (true) {
            skipSpaces();
            if (match('*') || match('×')) {
                value *= parseUnary();
            } else if (match('/') || match('÷')) {
                double divisor = parseUnary();
                if (Math.abs(divisor) < 1e-15) {
                    throw new IllegalArgumentException("division by zero");
                }
                value /= divisor;
            } else if (implicitMultiplicationAhead()) {
                value *= parseUnary();
            } else {
                return value;
            }
        }
    }

    private double parseUnary() {
        skipSpaces();
        if (match('+')) {
            return parseUnary();
        }
        if (match('-') || match('−')) {
            return -parseUnary();
        }
        if (match('√')) {
            return Math.sqrt(parseUnary());
        }
        return parsePower();
    }

    private double parsePower() {
        double base = parsePrimary();
        skipSpaces();
        if (match('^')) {
            return Math.pow(base, parseUnary());
        }
        return base;
    }

    private double parsePrimary() {
        skipSpaces();
        if (pos >= src.length()) {
            throw new IllegalArgumentException("unexpected end");
        }
        if (match('(')) {
            double value = parseAdditive();
            skipSpaces();
            if (!match(')')) {
                throw new IllegalArgumentException("missing )");
            }
            return value;
        }
        char c = src.charAt(pos);
        if (c == 'π' || c == 'Π' || src.startsWith("pi", pos)) {
            pos += (c == 'π' || c == 'Π') ? 1 : 2;
            return Math.PI;
        }
        if (src.startsWith("sqrt", pos)) {
            pos += 4;
            return Math.sqrt(parseParenthesizedOrUnary());
        }
        if (src.startsWith("abs", pos)) {
            pos += 3;
            return Math.abs(parseParenthesizedOrUnary());
        }
        if (Character.isDigit(c) || c == '.') {
            return parseNumber();
        }
        throw new IllegalArgumentException("unexpected char " + c);
    }

    private double parseParenthesizedOrUnary() {
        skipSpaces();
        if (match('(')) {
            double value = parseAdditive();
            skipSpaces();
            if (!match(')')) {
                throw new IllegalArgumentException("missing )");
            }
            return value;
        }
        return parseUnary();
    }

    private double parseNumber() {
        int start = pos;
        boolean dotSeen = false;
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (Character.isDigit(c)) {
                pos++;
            } else if (c == '.' && !dotSeen) {
                dotSeen = true;
                pos++;
            } else {
                break;
            }
        }
        if (start == pos) {
            throw new IllegalArgumentException("number expected");
        }
        return Double.parseDouble(src.substring(start, pos));
    }

    private boolean implicitMultiplicationAhead() {
        skipSpaces();
        if (pos >= src.length()) {
            return false;
        }
        char c = src.charAt(pos);
        return c == '(' || c == '√' || c == 'π' || c == 'Π'
                || src.startsWith("sqrt", pos) || src.startsWith("abs", pos);
    }

    private boolean match(char expected) {
        if (pos < src.length() && src.charAt(pos) == expected) {
            pos++;
            return true;
        }
        return false;
    }

    private void skipSpaces() {
        while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
            pos++;
        }
    }
}
