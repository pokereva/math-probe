package com.mathprobe.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 题库装载配置。
 *
 * @author mathprobe
 */
@ConfigurationProperties(prefix = "mathprobe.data")
public class DataProperties {

    /** 精编题库位置，Spring Resource 通配符。 */
    private String curatedLocations = "classpath:data/items/g*.json";

    /** 每个生成器家族的题量。 */
    private int generatorInstances = 8;

    public String getCuratedLocations() {
        return curatedLocations;
    }

    public void setCuratedLocations(String curatedLocations) {
        this.curatedLocations = curatedLocations;
    }

    public int getGeneratorInstances() {
        return generatorInstances;
    }

    public void setGeneratorInstances(int generatorInstances) {
        this.generatorInstances = generatorInstances;
    }
}
