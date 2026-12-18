package ru.ithub.app;

public record Lesson(long id, long learnerId, String subject, String tutor, int minutes, boolean paid) {
}
