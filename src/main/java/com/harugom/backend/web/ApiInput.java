package com.harugom.backend.web;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class ApiInput {
    private static final Pattern UUID_FORMAT = Pattern.compile(
        "[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}"
    );
    private static final Pattern DATE_FORMAT = Pattern.compile("[1-9][0-9]{3}-[0-9]{2}-[0-9]{2}");
    private static final Pattern MONTH_FORMAT = Pattern.compile("[1-9][0-9]{3}-[0-9]{2}");

    private ApiInput() {
    }

    public static UUID uuid(String value) {
        if (!UUID_FORMAT.matcher(value).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ID는 UUID 형식이어야 합니다.");
        }
        return UUID.fromString(value);
    }

    public static LocalDate date(String value) {
        if (DATE_FORMAT.matcher(value).matches()) {
            try {
                return LocalDate.parse(value);
            } catch (DateTimeParseException exception) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효한 날짜를 입력해 주세요.");
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "날짜는 YYYY-MM-DD 형식이어야 합니다.");
    }

    public static YearMonth month(String value) {
        if (MONTH_FORMAT.matcher(value).matches()) {
            try {
                return YearMonth.parse(value);
            } catch (DateTimeParseException exception) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "유효한 월을 입력해 주세요.");
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "월은 YYYY-MM 형식이어야 합니다.");
    }

    public static int pageSize(int value, int maximum) {
        if (value < 1 || value > maximum) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limit은 1~" + maximum + " 범위여야 합니다.");
        }
        return value;
    }
}
