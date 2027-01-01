/*
 * SPDX-FileCopyrightText: Copyright (c) 2023-2026 Yegor Bugayenko
 * SPDX-License-Identifier: MIT
 */
package com.yegor256;

import fakes.FakeAppender;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import org.apache.log4j.Level;
import org.apache.log4j.Logger;
import org.hamcrest.MatcherAssert;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * Test case for {@link Jaxec}.
 *
 * @since 0.1.0
 */
@SuppressWarnings("PMD.UnitTestContainsTooManyAsserts")
final class JaxecTest {

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void runsSimpleCommand(@TempDir final Path dir) {
        MatcherAssert.assertThat(
            "must work just fine",
            new Jaxec("date")
                .with("+%Y")
                .withHome(dir)
                .withRedirect(true)
                .exec()
                .stdout(),
            Matchers.containsString(
                Integer.toString(
                    Calendar.getInstance().get(Calendar.YEAR)
                )
            )
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void runsWithEnvironmentVariable(@TempDir final Path dir) {
        MatcherAssert.assertThat(
            "passes env variable to the process",
            new Jaxec("bash", "-c", "echo $FOO")
                .withEnv("FOO", "hello, world")
                .exec()
                .stdout(),
            Matchers.containsString("world")
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void doesNotLeakEnvironmentToSiblingCommands() throws IOException {
        final Jaxec parent = new Jaxec("bash", "-c", "echo $FOO");
        parent.withEnv("FOO", "leaky").execUnsafe();
        MatcherAssert.assertThat(
            "env variable must not leak to the sibling command",
            parent.execUnsafe().stdout(),
            Matchers.not(Matchers.containsString("leaky"))
        );
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void runsWithEnvironmentVariableInWindows() {
        MatcherAssert.assertThat(
            "passes env variable to the process on Windows",
            new Jaxec("cmd", "/c", "echo", "%FOO%")
                .withEnv("FOO", "hello, world")
                .exec()
                .stdout(),
            Matchers.containsString("world")
        );
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void simpleCommandInWindows() {
        MatcherAssert.assertThat(
            "must work just fine",
            new Jaxec("help")
                .with("echo")
                .withCheck(false)
                .exec()
                .stdout(),
            Matchers.containsString("ECHO")
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void runsMaven() {
        MatcherAssert.assertThat(
            "must work just fine",
            new Jaxec("mvn")
                .with("--version")
                .exec()
                .stdout(),
            Matchers.containsString("Apache Maven")
        );
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void runsMavenOnWindows() {
        MatcherAssert.assertThat(
            "must work just fine",
            new Jaxec("cmd")
                .with("/c")
                .with("mvn")
                .with("--version")
                .exec()
                .stdout(),
            Matchers.containsString("Apache Maven")
        );
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void listDirectoryInWindows(@TempDir final Path temp) throws IOException {
        Files.write(
            temp.resolve("test.txt"),
            "Hello Windows".getBytes(StandardCharsets.UTF_8)
        );
        MatcherAssert.assertThat(
            "must list files in directory",
            new Jaxec("cmd")
                .with("/c")
                .with("dir")
                .with("/b")
                .with(temp.toString())
                .exec()
                .stdout(),
            Matchers.containsString("test.txt")
        );
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void catchesErrorCodeInWindows() {
        Assertions.assertThrows(
            IllegalArgumentException.class,
            () -> new Jaxec("cmd")
                .with("/c")
                .with("type")
                .with("C:\\this-file-does-not-exist-at-all.txt")
                .exec(),
            "must throw on non-existent file"
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void runsWithMultipleArgs() {
        MatcherAssert.assertThat(
            "must work just fine",
            new Jaxec().with(Arrays.asList("date", "+%Y")).exec().stdout(),
            Matchers.containsString(
                Integer.toString(
                    Calendar.getInstance().get(Calendar.YEAR)
                )
            )
        );
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void runsWithMultipleArgsInWindows() {
        MatcherAssert.assertThat(
            "must work with multiple arguments",
            new Jaxec().with(Arrays.asList("cmd", "/c", "echo", "Hello", "World")).exec().stdout(),
            Matchers.containsString("Hello World")
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void ignoresStderr() {
        MatcherAssert.assertThat(
            "must work just fine",
            new Jaxec("head", "/file-is-absent")
                .withCheck(false)
                .withRedirect(false)
                .exec()
                .stdout(),
            Matchers.equalTo("")
        );
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void ignoresStderrInWindows() {
        MatcherAssert.assertThat(
            "must ignore stderr when redirect is false",
            new Jaxec("cmd", "/c", "type C:\\file-is-not-here.txt")
                .withCheck(false)
                .withRedirect(false)
                .exec()
                .stdout(),
            Matchers.equalTo("")
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void catchesStderr() {
        MatcherAssert.assertThat(
            "must work just fine",
            new Jaxec("cat", "/file-is-definitely-absent")
                .withCheck(false)
                .exec()
                .stderr(),
            Matchers.containsString("No such file or directory")
        );
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void catchesStderrInWindows() {
        MatcherAssert.assertThat(
            "must capture stderr",
            new Jaxec("cmd", "/c", "type C:\\file-is-absolutely-absent.txt")
                .withCheck(false)
                .exec()
                .stderr(),
            Matchers.containsString("cannot find the file")
        );
    }

    @Test
    void throwsExceptionOnWrongCommand() {
        Assertions.assertThrows(
            IOException.class,
            () -> new Jaxec("this-is-a-wrong-command")
                .withCheck(false)
                .execUnsafe(),
            "must work just fine"
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void preservesUnicode() {
        final String text = "Привет, друг!";
        MatcherAssert.assertThat(
            "must work just fine",
            new Jaxec("echo", text).exec().stdout(),
            Matchers.startsWith(text)
        );
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    @Disabled
    void preservesUnicodeInWindows() {
        final String text = "Привет, друг!";
        MatcherAssert.assertThat(
            "must preserve Unicode text",
            new Jaxec("cmd", "/c", "echo", text).exec().stdout(),
            Matchers.containsString(text)
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void sendsStdinToProcess() {
        MatcherAssert.assertThat(
            "must work just fine",
            new Jaxec("cat").withStdin("Hello, world!").exec().stdout(),
            Matchers.startsWith("Hello")
        );
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void sendsStdinToProcessInWindows() {
        MatcherAssert.assertThat(
            "must send stdin to process",
            new Jaxec("cmd", "/c", "findstr", ".*").withStdin("Hello, Windows!").exec().stdout(),
            Matchers.containsString("Hello, Windows!")
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void sendsEmptyStdinToProcess() {
        MatcherAssert.assertThat(
            "must work just fine",
            new Jaxec("cat").withStdin(new byte[] {}).exec().stdout(),
            Matchers.equalTo("")
        );
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void sendsEmptyStdinToProcessInWindows() {
        MatcherAssert.assertThat(
            "must handle empty stdin",
            new Jaxec("cmd", "/c", "findstr", ".*")
                .withStdin(new byte[] {})
                .withCheck(false)
                .exec()
                .stdout(),
            Matchers.equalTo("")
        );
    }

    @Test
    void runsInvalidCommand() {
        Assertions.assertThrows(
            IllegalArgumentException.class,
            () -> new Jaxec("/tmp/this-command-doesnt-exist")
                .withCheck(true)
                .exec(),
            "must work just fine"
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void catchesErrorCode() {
        Assertions.assertThrows(
            IllegalArgumentException.class,
            () -> new Jaxec("cat", "/the-file-is-absent.txt").exec(),
            "must work just fine"
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void redirectsStdout(@TempDir final Path temp) throws IOException {
        final Path out = temp.resolve("log.txt");
        MatcherAssert.assertThat(
            "must work just fine",
            new Jaxec("echo")
                .with("hello")
                .withStdout(ProcessBuilder.Redirect.to(out.toFile()))
                .exec()
                .stdout(),
            Matchers.equalTo("")
        );
        MatcherAssert.assertThat(
            "must work just fine",
            new String(Files.readAllBytes(out), StandardCharsets.UTF_8),
            // @checkstyle ProhibitLineSeparatorInStringsCheck (1 line)
            Matchers.equalTo("hello\n")
        );
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void redirectsStdoutInWindows(@TempDir final Path temp) throws IOException {
        final Path out = temp.resolve("log.txt");
        MatcherAssert.assertThat(
            "must redirect stdout",
            new Jaxec("cmd")
                .with("/c")
                .with("echo")
                .with("hello")
                .withStdout(ProcessBuilder.Redirect.to(out.toFile()))
                .exec()
                .stdout(),
            Matchers.equalTo("")
        );
        MatcherAssert.assertThat(
            "must write to file",
            new String(Files.readAllBytes(out), StandardCharsets.UTF_8),
            Matchers.containsString("hello")
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void redirectsStderr(@TempDir final Path temp) throws IOException {
        final Path out = temp.resolve("errors.txt");
        MatcherAssert.assertThat(
            "must work just fine",
            new Jaxec("tail")
                .with("/file-is-absent")
                .withStderr(ProcessBuilder.Redirect.to(out.toFile()))
                .withCheck(false)
                .withRedirect(false)
                .exec()
                .stdout(),
            Matchers.equalTo("")
        );
        MatcherAssert.assertThat(
            "must work just fine",
            new String(Files.readAllBytes(out), StandardCharsets.UTF_8),
            Matchers.containsString("No such file or directory")
        );
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void redirectsStderrInWindows(@TempDir final Path temp) throws IOException {
        final Path out = temp.resolve("errors.txt");
        MatcherAssert.assertThat(
            "must redirect stderr",
            new Jaxec("cmd")
                .with("/c")
                .with("type")
                .with("C:\\file-that-does-not-exist.txt")
                .withStderr(ProcessBuilder.Redirect.to(out.toFile()))
                .withCheck(false)
                .withRedirect(false)
                .exec()
                .stdout(),
            Matchers.equalTo("")
        );
        MatcherAssert.assertThat(
            "must write error to file",
            new String(Files.readAllBytes(out), StandardCharsets.UTF_8),
            Matchers.containsString("cannot find the file")
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void keepsStdoutRedirectAfterWithHome(@TempDir final Path temp) throws IOException {
        final Path home = temp.resolve("home");
        Files.createDirectory(home);
        final Path out = temp.resolve("out.txt");
        new Jaxec("pwd")
            .withStdout(ProcessBuilder.Redirect.to(out.toFile()))
            .withHome(home)
            .exec();
        MatcherAssert.assertThat(
            "must keep the stdout redirect configured before withHome",
            new String(Files.readAllBytes(out), StandardCharsets.UTF_8).trim(),
            Matchers.equalTo(home.toRealPath().toString())
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void keepsMergedStreamsAfterWithHome(@TempDir final Path temp) {
        MatcherAssert.assertThat(
            "must keep the merged streams configured before withHome",
            new Jaxec("bash", "-c", "echo OUT; echo ERR 1>&2")
                .withRedirect(true)
                .withHome(temp)
                .exec()
                .stdout(),
            Matchers.containsString("ERR")
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void keepsStdinRedirectAfterWithHome(@TempDir final Path temp) throws IOException {
        final Path home = temp.resolve("home");
        Files.createDirectory(home);
        final Path stdin = temp.resolve("stdin.txt");
        Files.write(stdin, "from file".getBytes(StandardCharsets.UTF_8));
        final ProcessBuilder builder = new ProcessBuilder();
        builder.redirectInput(ProcessBuilder.Redirect.from(stdin.toFile()));
        MatcherAssert.assertThat(
            "must keep the stdin redirect configured before withHome",
            new Jaxec(
                builder,
                Collections.singletonList("cat"),
                true,
                new ByteArrayInputStream(new byte[] {})
            ).withHome(home).exec().stdout().trim(),
            Matchers.equalTo("from file")
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void stderrIsLoggedToLoggingFacility() {
        final FakeAppender appender = new FakeAppender();
        final Logger logger = Logger.getLogger("com.jcabi.log.VerboseProcess");
        final Level original = logger.getLevel();
        logger.setLevel(Level.WARN);
        logger.addAppender(appender);
        try {
            new Jaxec("sh", "-c", "echo 'Error message' >&2 && exit 1")
                .withCheck(false)
                .withRedirect(false)
                .exec();
            MatcherAssert.assertThat(
                "stderr must be logged at WARN level",
                appender.getMessages(),
                Matchers.hasItem(Matchers.containsString("Error message"))
            );
            MatcherAssert.assertThat(
                "log level must be WARN",
                appender.getLevels(),
                Matchers.hasItem(Level.WARN)
            );
        } finally {
            logger.removeAppender(appender);
            logger.setLevel(original);
        }
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void stdoutIsLoggedToLoggingFacility() {
        final FakeAppender appender = new FakeAppender();
        final Logger logger = Logger.getLogger("com.jcabi.log.VerboseProcess");
        final Level original = logger.getLevel();
        logger.setLevel(Level.DEBUG);
        logger.addAppender(appender);
        try {
            new Jaxec("echo", "Hello from stdout")
                .withRedirect(true)
                .exec();
            MatcherAssert.assertThat(
                "stdout must be logged at DEBUG level",
                appender.getMessages(),
                Matchers.hasItem(Matchers.containsString("Hello from stdout"))
            );
            MatcherAssert.assertThat(
                "log level must be DEBUG",
                appender.getLevels(),
                Matchers.hasItem(Level.DEBUG)
            );
        } finally {
            logger.removeAppender(appender);
            logger.setLevel(original);
        }
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void stderrIsLoggedToLoggingFacilityInWindows() {
        final FakeAppender appender = new FakeAppender();
        final Logger logger = Logger.getLogger("com.jcabi.log.VerboseProcess");
        final Level original = logger.getLevel();
        logger.setLevel(Level.WARN);
        logger.addAppender(appender);
        try {
            new Jaxec("cmd", "/c", "echo Error message>&2 && exit 1")
                .withCheck(false)
                .withRedirect(false)
                .exec();
            MatcherAssert.assertThat(
                "stderr must be logged at WARN level",
                appender.getMessages(),
                Matchers.hasItem(Matchers.containsString("Error message"))
            );
            MatcherAssert.assertThat(
                "log level must be WARN",
                appender.getLevels(),
                Matchers.hasItem(Level.WARN)
            );
        } finally {
            logger.removeAppender(appender);
            logger.setLevel(original);
        }
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void stdoutIsLoggedToLoggingFacilityInWindows() {
        final FakeAppender appender = new FakeAppender();
        final Logger logger = Logger.getLogger("com.jcabi.log.VerboseProcess");
        final Level original = logger.getLevel();
        logger.setLevel(Level.DEBUG);
        logger.addAppender(appender);
        try {
            new Jaxec("cmd", "/c", "echo Hello from Windows stdout")
                .withRedirect(true)
                .exec();
            MatcherAssert.assertThat(
                "stdout must be logged at DEBUG level",
                appender.getMessages(),
                Matchers.hasItem(Matchers.containsString("Hello from Windows stdout"))
            );
            MatcherAssert.assertThat(
                "log level must be DEBUG",
                appender.getLevels(),
                Matchers.hasItem(Level.DEBUG)
            );
        } finally {
            logger.removeAppender(appender);
            logger.setLevel(original);
        }
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void killsCommandThatRunsTooLong() {
        Assertions.assertThrows(
            IllegalArgumentException.class,
            () -> new Jaxec("sleep", "30")
                .withTimeout(Duration.ofMillis(100L))
                .exec(),
            "must not wait for a command that exceeds the timeout"
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void waitsForCommandThatFitsIntoTimeout() {
        MatcherAssert.assertThat(
            "must not interrupt a command that is fast enough",
            new Jaxec("echo", "quick")
                .withTimeout(Duration.ofSeconds(30L))
                .exec()
                .stdout(),
            Matchers.startsWith("quick")
        );
    }

    @Test
    void rejectsNullTimeout() {
        Assertions.assertThrows(
            IllegalArgumentException.class,
            () -> new Jaxec("echo").withTimeout(null),
            "must not accept NULL as a timeout"
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    @Timeout(60L)
    void readsStdoutLargerThanPipeBuffer() {
        MatcherAssert.assertThat(
            "must not hang when the command floods the STDOUT",
            new Jaxec(
                "bash", "-c",
                "for i in $(seq 1 9999); do echo 'the quick brown fox jumps over'; done"
            ).exec().stdout(),
            Matchers.hasLength(Matchers.greaterThan(65_536))
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    @Timeout(60L)
    void readsStderrLargerThanPipeBuffer() {
        MatcherAssert.assertThat(
            "must not hang when the command floods the STDERR",
            new Jaxec(
                "bash", "-c",
                "for i in $(seq 1 9999); do echo 'a lazy dog sleeps' 1>&2; done"
            ).withRedirect(false).exec().stderr(),
            Matchers.hasLength(Matchers.greaterThan(65_536))
        );
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    @Timeout(60L)
    void sendsStdinLargerThanPipeBuffer() {
        final byte[] input = new byte[256 * 1024];
        Arrays.fill(input, (byte) 'x');
        input[input.length - 1] = '\n';
        MatcherAssert.assertThat(
            "must not hang when the STDIN is larger than the pipe buffer",
            new Jaxec("cat").withStdin(input).exec().stdout(),
            Matchers.equalTo(new String(input, StandardCharsets.UTF_8))
        );
    }
}
