package com.mathprobe.psychometric;

/**
 * 正态分布工具。
 *
 * <p>JDK 没有内置 erf，这里用 Abramowitz-Stegun 7.1.26（最大绝对误差 1.5e-7），对年级后验与百分位
 * 的计算精度绰绰有余，且不引入第三方统计库。</p>
 *
 * @author mathprobe
 */
public final class Stats {

    private Stats() {
    }

    /**
     * 标准正态密度。
     *
     * @param z 标准化值
     * @return 密度
     */
    public static double normalPdf(double z) {
        return Math.exp(-0.5 * z * z) / Math.sqrt(2 * Math.PI);
    }

    /**
     * 标准正态分布函数。
     *
     * @param z 标准化值
     * @return 累积概率
     */
    public static double normalCdf(double z) {
        return 0.5 * (1.0 + erf(z / Math.sqrt(2.0)));
    }

    /**
     * 误差函数。
     *
     * @param x 自变量
     * @return erf(x)
     */
    public static double erf(double x) {
        double sign = x < 0 ? -1.0 : 1.0;
        double ax = Math.abs(x);
        double t = 1.0 / (1.0 + 0.3275911 * ax);
        double poly = (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t
                + 0.254829592) * t;
        return sign * (1.0 - poly * Math.exp(-ax * ax));
    }

    /**
     * 标准正态分布函数的反函数。
     *
     * <p>用于题目在线校准：把"实测答对率"换算成 θ 轴上的难度位置（Rasch 尺度）。采用 Acklam 近似，
     * 相对误差小于 1.15e-9；只在 (0, 1) 开区间上调用，边界由调用方截断。</p>
     *
     * @param p 累积概率，取值 (0, 1)
     * @return 分位数 z
     */
    public static double inverseNormalCdf(double p) {
        double q = clamp(p, 1e-9, 1.0 - 1e-9);
        double[] a = {-3.969683028665376e+01, 2.209460984245205e+02, -2.759285104469687e+02,
                1.383577518672690e+02, -3.066479806614716e+01, 2.506628277459239e+00};
        double[] b = {-5.447609879822406e+01, 1.615858368580409e+02, -1.556989798598866e+02,
                6.680131188771972e+01, -1.328068155288572e+01};
        double[] c = {-7.784894002430293e-03, -3.223964580411365e-01, -2.400758277161838e+00,
                -2.549732539343734e+00, 4.374664141464968e+00, 2.938163982698783e+00};
        double[] d = {7.784695709041462e-03, 3.224671290700398e-01, 2.445134137142996e+00,
                3.754408661907416e+00};
        double pLow = 0.02425;
        double pHigh = 1.0 - pLow;
        if (q < pLow) {
            double r = Math.sqrt(-2.0 * Math.log(q));
            return (((((c[0] * r + c[1]) * r + c[2]) * r + c[3]) * r + c[4]) * r + c[5])
                    / ((((d[0] * r + d[1]) * r + d[2]) * r + d[3]) * r + 1.0);
        }
        if (q > pHigh) {
            double r = Math.sqrt(-2.0 * Math.log(1.0 - q));
            return -(((((c[0] * r + c[1]) * r + c[2]) * r + c[3]) * r + c[4]) * r + c[5])
                    / ((((d[0] * r + d[1]) * r + d[2]) * r + d[3]) * r + 1.0);
        }
        double r = q - 0.5;
        double s = r * r;
        return (((((a[0] * s + a[1]) * s + a[2]) * s + a[3]) * s + a[4]) * s + a[5]) * r
                / (((((b[0] * s + b[1]) * s + b[2]) * s + b[3]) * s + b[4]) * s + 1.0);
    }

    /**
     * 把值限定在闭区间内。
     *
     * @param v   值
     * @param min 下界
     * @param max 上界
     * @return 限定后的值
     */
    public static double clamp(double v, double min, double max) {
        if (Double.isNaN(v)) {
            return min;
        }
        return Math.max(min, Math.min(max, v));
    }
}
