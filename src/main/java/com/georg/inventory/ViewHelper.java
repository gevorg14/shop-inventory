package com.georg.inventory;

import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Currency;
import java.util.Locale;

@Component("view")
public class ViewHelper {
    public String money(BigDecimal value) {
        NumberFormat format = NumberFormat.getCurrencyInstance(Locale.UK);
        format.setCurrency(Currency.getInstance("EUR"));
        return format.format(value);
    }

    public String time(Instant value) {
        return DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH)
                .withZone(ZoneId.of("Europe/Riga")).format(value);
    }
}
