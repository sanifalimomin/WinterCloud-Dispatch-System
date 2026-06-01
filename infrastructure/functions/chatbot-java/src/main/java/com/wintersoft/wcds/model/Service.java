package com.wintersoft.wcds.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

public record Service(
    @JsonProperty("serviceAccessCode") String serviceAccessCode,
    @JsonProperty("name") String name,
    @JsonProperty("description") String description,
    @JsonProperty("hourlyRate") BigDecimal hourlyRate,
    @JsonProperty("discountCode") String discountCode,
    @JsonProperty("availability") String availability
) {}
