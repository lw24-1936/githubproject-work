package com.openradar.common;

import java.util.List;

public record PageResult<T>(List<T> list, int page, int pageSize, long total) {
}

