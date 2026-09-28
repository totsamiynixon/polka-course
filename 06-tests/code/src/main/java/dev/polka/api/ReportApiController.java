package dev.polka.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import dev.polka.repository.PopularBook;
import dev.polka.service.ReportService;

/** Отчёты. Отдаём record из отчёта как есть: это не сущность, а готовый набор данных для ответа. */
@RestController
@RequestMapping("/api/reports")
public class ReportApiController {

    private final ReportService reportService;

    public ReportApiController(ReportService reportService) {
        this.reportService = reportService;
    }

    // GET /api/reports/popular-books?limit=3
    @GetMapping("/popular-books")
    public List<PopularBook> popularBooks(@RequestParam(defaultValue = "5") int limit) {
        return reportService.popularBooks(limit);
    }
}
