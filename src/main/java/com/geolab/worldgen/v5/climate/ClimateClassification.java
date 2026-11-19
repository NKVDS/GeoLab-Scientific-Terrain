package com.geolab.worldgen.v5.climate;

/**
 * Köppen-Trewartha-Thornthwaite climate classification system with dual-layer terminology
 * (layman intuitive guide and scientific geographic principles) for UI presets and HUD broadcasts.
 */
public final class ClimateClassification {

    private ClimateClassification() {}

    public static String getKoppenCode(String thermalCode, String seasonCode) {
        String t = (thermalCode == null ? "DC" : thermalCode.trim()).toUpperCase();
        String s = (seasonCode == null ? "w" : seasonCode.trim()).toLowerCase();
        if (!s.equals("f") && !s.equals("w") && !s.equals("s")) s = "w";

        return switch (t) {
            case "A" -> "Af";
            case "B" -> "BWk";
            case "C" -> "C" + s + "a";
            case "DO" -> "Cfb";
            case "DC" -> "D" + s + "b";
            case "E" -> "D" + s + "c";
            case "F" -> "ET";
            default -> "D" + s + "b";
        };
    }

    public static String getTrewarthaName(String thermalCode) {
        String t = (thermalCode == null ? "DC" : thermalCode.trim()).toUpperCase();
        return switch (t) {
            case "A" -> "A (热带多雨带)";
            case "B" -> "B (干旱半干旱带)";
            case "C" -> "C (暖温亚热带)";
            case "DO" -> "Do (温带海洋带)";
            case "DC" -> "Dc (温带大陆带)";
            case "E" -> "E (亚寒带针叶林带)";
            case "F" -> "F (极地冰雪苔原带)";
            default -> "Dc (温带大陆带)";
        };
    }

    public static String getMoistureName(String moistureClass) {
        if (moistureClass == null) return "Im-B (湿润)";
        String m = moistureClass.trim().toUpperCase();
        return switch (m) {
            case "IM-A" -> "Im-A (过湿, Im ≥ +100)";
            case "IM-B" -> "Im-B (湿润, +20 ≤ Im < +100)";
            case "IM-C" -> "Im-C (半湿润, -20 ≤ Im < +20)";
            case "IM-D/E", "IM-D_E" -> "Im-D/E (半干旱/干旱, Im < -20)";
            default -> moistureClass;
        };
    }

    public static String getSeasonName(String seasonCode) {
        if (seasonCode == null) return "f (常年湿润)";
        String s = seasonCode.trim().toLowerCase();
        return switch (s) {
            case "f" -> "f (全年湿润)";
            case "w" -> "w (夏雨冬干)";
            case "s" -> "s (冬雨夏干)";
            default -> seasonCode;
        };
    }

    public static String getFullClassificationCode(String thermalCode, String moistureClass, String seasonCode) {
        String t = (thermalCode == null ? "Dc" : thermalCode.trim());
        String m = (moistureClass == null ? "Im-B" : moistureClass.trim());
        String koppen = getKoppenCode(thermalCode, seasonCode);
        return "Trewartha " + t + " / Köppen " + koppen + " → 高山高寒 ETH (" + m + ")";
    }

    public static String getLaymanDescription(String thermalCode, String moistureClass) {
        String t = (thermalCode == null ? "DC" : thermalCode.trim()).toUpperCase();
        return switch (t) {
            case "A" -> "热带赤道环境：常年高温，山麓炎热，高海拔处出现壮丽热带高山雪峰与云雾林。";
            case "B" -> "干旱荒漠环境：少雨干燥，昼夜温差极大，山体裸露岩石风化剧烈，雪线极高。";
            case "C" -> "暖温亚热带环境：四季温和，山麓植被丰富，高海拔带寒冷且季节性降雪分明。";
            case "DO" -> "温带海洋环境：受西风带持续吹拂，气候温凉湿润，终年多雨雪，雪线低且积雪深厚。";
            case "DC" -> "温带大陆环境：四季分明，夏季温暖冬季寒冷，典型大陆性高山峡谷景观。";
            case "E" -> "亚寒带环境：长冬严寒，短夏凉爽，山体大部处于冻土与永久冰雪带。";
            case "F" -> "极地极寒环境：终年冰封，常年低温处于冰点以下，现代冰川与角峰冰斗遍布。";
            default -> "标准温带高山环境：峡谷深切，积雪分明。";
        };
    }

    public static String getScientificDescription(String thermalCode, String moistureClass) {
        String t = (thermalCode == null ? "DC" : thermalCode.trim()).toUpperCase();
        return switch (t) {
            case "A" -> "低纬赤道辐合带 (ITCZ)，太阳直射角大，基底辐射平衡盈余，垂直递减率驱动深厚垂直自然带谱。";
            case "B" -> "副热带高气压下沉气流控制或深居内陆，干燥度极高，降水蒸发比失衡，物理机械风化主导。";
            case "C" -> "季风与副热带过渡区，季节性气团交替，水热配合显著，垂直气候梯度变化丰富。";
            case "DO" -> "盛行西风带与极锋气旋控制区，海洋性缓冲显著，年温差小，云量丰富，凝结高度低。";
            case "DC" -> "内陆中纬度西风下风向，大陆性气候特征突出，冬夏年较差大，冻融循环与流水侵蚀并存。";
            case "E" -> "副极地低压带与极地气团交锋区，极锋气旋活跃，负积温主导，融冻泥流与冰缘地貌发育。";
            case "F" -> "极地冷高压主导，太阳辐射倾角极低或极夜，地表终年处于负温平衡，冰川动力地貌主导。";
            default -> "中纬度高山自然带系统。";
        };
    }
}
