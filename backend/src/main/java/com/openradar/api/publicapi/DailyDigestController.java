package com.openradar.api.publicapi;

import com.openradar.common.ApiResponse;
import com.openradar.common.BusinessException;
import com.openradar.digest.DailyDigestService;
import com.openradar.digest.DailyDigestView;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/digests")
public class DailyDigestController {
    private final DailyDigestService service;

    public DailyDigestController(DailyDigestService service) {
        this.service = service;
    }

    @GetMapping("/latest")
    public ApiResponse<DailyDigestView> latest() {
        return ApiResponse.success(service.latest().orElse(null));
    }

    @GetMapping("/{date}")
    public ApiResponse<DailyDigestView> byDate(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.success(service.byDate(date)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "该日期暂无增长简报")));
    }
}
