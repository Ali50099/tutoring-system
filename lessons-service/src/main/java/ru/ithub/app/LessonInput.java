package ru.ithub.app;

public record LessonInput(long learnerId, String subject, String tutor, int minutes, boolean paid) {
}
