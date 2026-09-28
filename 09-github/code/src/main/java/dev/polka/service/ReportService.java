package dev.polka.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import dev.polka.repository.PopularBook;
import dev.polka.repository.ReportRepository;

/** Отчёты для библиотеки. */
@Service
public class ReportService {

    private final ReportRepository reports;

    public ReportService(ReportRepository reports) {
        this.reports = reports;
    }

    @Transactional(readOnly = true)
    public List<PopularBook> popularBooks(int limit) {
        return reports.findPopularBooks(Math.clamp(limit, 1, 50));
    }
}
