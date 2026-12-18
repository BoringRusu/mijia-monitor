package com.mijia.acmonitor.data.mijia

/**
 * Translates MIoT-Spec English service/property/enum names into concise Chinese annotations
 * for display alongside raw English identifiers in the Raw MIoT Inspector.
 */
object MiotZhGlossary {

    private val cjkRegex = Regex("[\\u4E00-\\u9FFF]")

    private val serviceMap: Map<String, String> = mapOf(
        "device information" to "设备信息",
        "air conditioner" to "空调主控",
        "fan control" to "风速与扫风",
        "environment" to "环境传感",
        "alarm" to "提示音",
        "indicator light" to "指示灯",
        "power consumption" to "能耗计量",
        "filter" to "滤网耗材",
        "product appearance" to "外观信息",
        "air conditioner dev mode" to "工程开发模式",
        "electricity" to "用电统计",
        "maintenance" to "维护与自清洁",
        "enhance" to "增强控制",
        "machine-state" to "底层硬件状态",
        "flag-bit" to "保护与故障标志",
        "single-smart-scene" to "单机智能场景",
        "mosquito-repellent" to "驱蚊模块",
        "favorite-type-data" to "收藏模式数据",
        "system-parm" to "系统底层参数",
        "battery" to "电池状态",
        "dryer" to "干衣机主控",
        "air purifier" to "空气净化器",
        "dehumidifier" to "除湿机",
        "switch" to "开关控制",
        "outlet" to "智能插座",
        "lock" to "智能门锁",
        "smoke sensor" to "烟感报警器",
        "thermostat" to "温控器",
    )

    private val propertyMap: Map<String, String> = mapOf(
        "device manufacturer" to "设备制造商",
        "device model" to "设备型号",
        "device id" to "设备 ID",
        "current firmware version" to "当前固件版本",
        "firmware version" to "固件版本",
        "serial number" to "设备序列号",
        "switch status" to "开关状态",
        "on" to "电源开关",
        "mode" to "运行模式",
        "device fault" to "设备故障码",
        "fault" to "故障码",
        "status" to "工作状态",
        "target temperature" to "设定温度",
        "eco" to "节能模式",
        "heater" to "电辅热",
        "dryer" to "干燥/防霉",
        "sleep mode" to "睡眠模式",
        "target humidity" to "目标湿度",
        "unstraight blowing" to "防直吹",
        "favorite on" to "收藏模式开关",
        "favorite type" to "收藏模式类型",
        "fan level" to "风速档位",
        "vertical swing" to "上下扫风",
        "horizontal swing" to "左右扫风",
        "vertical angle" to "导风板垂直角度",
        "temperature" to "环境温度",
        "relative humidity" to "相对湿度",
        "brightness" to "亮度",
        "power consumption" to "累计用电量",
        "electric power" to "实时功率",
        "filter life level" to "滤网剩余寿命",
        "appearance color" to "外观配色",
        "cooling effect" to "制冷效果偏好",
        "heating effect" to "制热效果偏好",
        "relieve air deflector condensation" to "防导风板凝露",
        "cooling outdoor fan noise reduction" to "制冷外机降噪",
        "cooling indoor fan noise reduction" to "制冷内机降噪",
        "heating outdoor fan noise reduction" to "制热外机降噪",
        "heating indoor fan noise reduction" to "制热内机降噪",
        "improve heat tar temp stop" to "制热停机温差优化",
        "time-count" to "通电/计时计数",
        "electricity-info" to "电量信息上报开关",
        "clean" to "自清洁参数",
        "examine" to "自检状态",
        "running-duration" to "累计运行时长",
        "clean-process" to "自清洁进度",
        "fan-percent" to "风速百分比",
        "timer" to "定时关机/开机",
        "sleep-diy" to "自定义睡眠曲线",
        "secondpart-of-hswing" to "分段左右扫风",
        "humidity-range" to "湿度控制区间",
        "tp-and-humidity" to "温湿双控参考温度",
        "room-size" to "房间面积设定",
        "maxfan-select" to "最大风量选择",
        "indoor-pipe-temp" to "室内盘管温度",
        "indoor-fan-speed" to "内机风机转速 (RPM)",
        "real-heater-switch" to "真实电辅热工作状态",
        "realindoor-fan-lever" to "内机实际运行风档",
        "lightactivated-level" to "环境光感等级",
        "outdoor-temp" to "室外环境温度",
        "outdoor-pipe-temp" to "外机盘管温度",
        "outdoor-exhaust-temp" to "外机排气温度",
        "outdoor-fan-lever" to "外机风扇档位",
        "compressor-frequency" to "压缩机运行频率",
        "fourway-valve-switch" to "四通阀状态 (制热/化霜)",
        "outdoor-mach-current" to "外机电流",
        "outdoor-mach-voltage" to "外机电压",
        "expansion-valve" to "电子膨胀阀开度",
        "longitude-latitude" to "经纬度定位标志",
        "air-fresh-fan-speed" to "新风风机转速",
        "dew-point-temper" to "露点温度",
        "version" to "内外机固件版本串",
        "external-serial-no" to "外机序列号",
        "bk-serial-no" to "备份模块序列号",
        "module-temp" to "电控模块温度",
        "fault-value" to "保护/限频标志位",
        "auto-cooling" to "自动制冷阈值",
        "automatic-heating" to "自动制热阈值",
        "auto-dry" to "自动除湿阈值",
        "run-dark-sleep" to "关灯自动睡眠",
        "mosquito-life" to "驱蚊片剩余寿命",
        "user-defined-mode" to "自定义模式参数",
        "inner-unit-parm" to "内机工程调试参数",
        "outdoor-unit-parm-a" to "外机工程参数 A",
        "outdoor-unit-parm-b" to "外机工程参数 B",
        "outdoor-unit-parm-c" to "外机工程参数 C",
        "outdoor-unit-parm-d" to "外机工程参数 D",
        "outdoor-unit-parm-e" to "外机工程参数 E",
        "outdoor-unit-parm-f" to "外机工程参数 F",
        "outdoor-unit-parm-g" to "外机工程参数 G",
        "outdoor-unit-parm-h" to "外机工程参数 H",
        "battery-level" to "电池电量",
        "battery level" to "电池电量",
        "pm2.5-density" to "PM2.5 浓度",
        "pm2.5 density" to "PM2.5 浓度",
        "motor-speed" to "电机转速",
        "left-time" to "剩余时间",
        "left time" to "剩余时间",
        "drying-level" to "烘干程度",
        "drying level" to "烘干程度",
        "water-level" to "水位状态",
        "water tank" to "水箱状态",
    )

    private val valueWordMap: Map<String, String> = mapOf(
        "cool" to "制冷",
        "heat" to "制热",
        "dry" to "除湿",
        "fan" to "送风",
        "auto" to "自动",
        "off" to "关闭",
        "on" to "开启",
        "idle" to "空闲",
        "busy" to "运行中",
        "paused" to "已暂停",
        "comfort" to "舒适",
        "custom" to "自定义",
        "white" to "白色",
        "default" to "默认",
        "clear" to "已清除/无告警",
        "none" to "无",
        "normal" to "正常",
        "low" to "低",
        "medium" to "中",
        "high" to "高",
        "silent" to "静音",
        "turbo" to "强劲",
    )

    private val tokenMap: Map<String, String> = mapOf(
        "indoor" to "室内",
        "outdoor" to "室外",
        "pipe" to "盘管",
        "temp" to "温度",
        "temperature" to "温度",
        "humidity" to "湿度",
        "fan" to "风扇",
        "speed" to "转速",
        "level" to "档位",
        "lever" to "档位",
        "power" to "功率",
        "voltage" to "电压",
        "current" to "电流",
        "compressor" to "压缩机",
        "frequency" to "频率",
        "valve" to "阀门",
        "heater" to "加热",
        "switch" to "开关",
        "fault" to "故障",
        "filter" to "滤网",
        "life" to "寿命",
        "battery" to "电池",
        "mode" to "模式",
        "status" to "状态",
        "time" to "时间",
        "left" to "剩余",
        "clean" to "清洁",
        "swing" to "扫风",
        "module" to "模块",
        "exhaust" to "排气",
        "error" to "异常",
    )

    fun containsCjk(text: String): Boolean = cjkRegex.containsMatchIn(text)

    fun translateService(name: String, typeUrn: String = ""): String? {
        if (name.isBlank() || containsCjk(name)) return null
        val slug = extractSlug(typeUrn)
        serviceMap[name.trim().lowercase()]?.let { return it }
        if (slug.isNotBlank()) {
            serviceMap[slug]?.let { return it }
        }
        return translateTokensFallback(name)
    }

    fun translateProperty(name: String, typeUrn: String = ""): String? {
        if (name.isBlank() || containsCjk(name)) return null
        val normalizedName = name.trim().lowercase()
        val slug = extractSlug(typeUrn)
        propertyMap[normalizedName]?.let { return it }
        if (slug.isNotBlank()) {
            propertyMap[slug]?.let { return it }
        }
        return translateTokensFallback(name)
    }

    fun translateValueHint(displayValue: String): String? {
        if (displayValue.isBlank()) return null
        // Extract leading English word if formatted like "Heat (5)" or "Level5 (5)" or "P2.1 CLEAR (-7)"
        val cleaned = displayValue.substringBefore(" (").trim()
        if (cleaned.isBlank() || containsCjk(cleaned)) return null

        val lower = cleaned.lowercase()
        valueWordMap[lower]?.let { return it }

        Regex("""^(?:level|lever)\s*(\d+)$""").matchEntire(lower)?.let { match ->
            return "${match.groupValues[1]} 档"
        }
        if (lower.contains("clear")) {
            return "无告警/正常"
        }
        return null
    }

    private fun extractSlug(urn: String): String {
        val parts = urn.split(":")
        return if (parts.size >= 4) parts[3].lowercase() else ""
    }

    private fun translateTokensFallback(raw: String): String? {
        val tokens = raw.lowercase()
            .split('-', '_', ' ')
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        val translated = tokens.mapNotNull { tokenMap[it] }
        return if (translated.size >= 2 || (tokens.size == 1 && translated.size == 1)) {
            translated.distinct().joinToString("")
        } else {
            null
        }
    }
}
