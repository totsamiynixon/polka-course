package dev.polka.web;

import dev.polka.repository.BookAvailability;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Данные HTML-формы книги. Обычный класс с геттерами и сеттерами:
 * Spring заполнит поля из формы по именам (input name="title" → setTitle),
 * а Thymeleaf прочитает их через геттеры, чтобы показать форму заполненной.
 */
public class BookForm {

    @NotBlank(message = "Укажите название")
    @Size(max = 255, message = "Название не длиннее 255 символов")
    private String title;

    @NotBlank(message = "Укажите автора")
    @Size(max = 255, message = "Имя автора не длиннее 255 символов")
    private String author;

    @Min(value = 1, message = "Год должен быть положительным")
    @Max(value = 2100, message = "Год не может быть больше 2100")
    private Integer publishedYear;

    @NotNull(message = "Укажите количество экземпляров")
    @Min(value = 1, message = "Нужен хотя бы один экземпляр")
    @Max(value = 1000, message = "Не больше 1000 экземпляров")
    private Integer totalCopies = 1;

    /** Заполнить форму данными существующей книги — для страницы редактирования. */
    public static BookForm from(BookAvailability book) {
        BookForm form = new BookForm();
        form.setTitle(book.getTitle());
        form.setAuthor(book.getAuthor());
        form.setPublishedYear(book.getPublishedYear());
        form.setTotalCopies(book.getTotalCopies());
        return form;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public Integer getPublishedYear() {
        return publishedYear;
    }

    public void setPublishedYear(Integer publishedYear) {
        this.publishedYear = publishedYear;
    }

    public Integer getTotalCopies() {
        return totalCopies;
    }

    public void setTotalCopies(Integer totalCopies) {
        this.totalCopies = totalCopies;
    }
}
