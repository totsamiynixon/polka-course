package dev.polka.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Книга (издание). Поле publishedYear Spring сам сопоставит с колонкой published_year:
 * camelCase в Java превращается в snake_case в БД.
 */
@Entity
@Table(name = "books")
public class Book {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;

    private String author;

    private Integer publishedYear; // Integer, а не int: год может быть неизвестен (NULL в БД)

    private int totalCopies;

    protected Book() {
    }

    public Book(String title, String author, Integer publishedYear, int totalCopies) {
        this.title = title;
        this.author = author;
        this.publishedYear = publishedYear;
        this.totalCopies = totalCopies;
    }

    public void update(String title, String author, Integer publishedYear, int totalCopies) {
        this.title = title;
        this.author = author;
        this.publishedYear = publishedYear;
        this.totalCopies = totalCopies;
    }

    public Long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getAuthor() {
        return author;
    }

    public Integer getPublishedYear() {
        return publishedYear;
    }

    public int getTotalCopies() {
        return totalCopies;
    }
}
