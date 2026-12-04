package com.jlearning.console;

import com.jlearning.console.ConsoleArguments.Command;
import com.jlearning.console.ConsoleArguments.Output;
import com.jlearning.console.ConsoleArguments.UsageException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ConsoleArgumentsTest {

    @Test
    void noArgumentsIngestsEverySourceAsAManualRun() {
        ConsoleArguments args = ConsoleArguments.parse();

        assertThat(args.command()).isEqualTo(Command.INGEST);
        assertThat(args.sourceId()).isNull();
        assertThat(args.scheduled()).isFalse();
        assertThat(args.output()).isEqualTo(Output.NORMAL);
    }

    @Test
    void readsEveryIngestOption() {
        UUID id = UUID.randomUUID();

        ConsoleArguments args = ConsoleArguments.parse("ingest", "--source=" + id, "--trigger=SCHEDULED", "--quiet");

        assertThat(args.sourceId()).isEqualTo(id);
        assertThat(args.scheduled()).isTrue();
        assertThat(args.output()).isEqualTo(Output.QUIET);
    }

    @Test
    void statusTakesALimit() {
        ConsoleArguments args = ConsoleArguments.parse("status", "--limit=12");

        assertThat(args.command()).isEqualTo(Command.STATUS);
        assertThat(args.limit()).isEqualTo(12);
        assertThat(ConsoleArguments.parse("status").limit()).isEqualTo(ConsoleArguments.DEFAULT_LIMIT);
    }

    @Test
    void embedChecksPendingItemsOrEveryItem() {
        ConsoleArguments pending = ConsoleArguments.parse("embed");
        assertThat(pending.command()).isEqualTo(Command.EMBED);
        assertThat(pending.all()).isFalse();

        ConsoleArguments all = ConsoleArguments.parse("embed", "--all", "--quiet");
        assertThat(all.all()).isTrue();
        assertThat(all.output()).isEqualTo(Output.QUIET);
    }

    @Test
    void allOnlyGoesWithEmbedAndEmbedTakesNoSource() {
        assertThatThrownBy(() -> ConsoleArguments.parse("ingest", "--all"))
                .isInstanceOf(ConsoleArguments.UsageException.class).hasMessageContaining("--all");
        assertThatThrownBy(() -> ConsoleArguments.parse("embed", "--source=" + UUID.randomUUID()))
                .isInstanceOf(ConsoleArguments.UsageException.class).hasMessageContaining("embed");
    }

    @Test
    void helpWinsOverEverythingElse() {
        assertThat(ConsoleArguments.parse("status", "--help").command()).isEqualTo(Command.HELP);
        assertThat(ConsoleArguments.parse("help").command()).isEqualTo(Command.HELP);
    }

    @Test
    void springPropertiesArePassedOverNotRejected() {
        ConsoleArguments args = ConsoleArguments.parse("--logging.file.name=/tmp/x.log",
                "--jlearning.console.heartbeat=5s", "--verbose");

        assertThat(args.output()).isEqualTo(Output.VERBOSE);
    }

    @Test
    void rejectsWhatItCannotUnderstand() {
        assertThatThrownBy(() -> ConsoleArguments.parse("--source=nope"))
                .isInstanceOf(UsageException.class).hasMessageContaining("UUID");
        assertThatThrownBy(() -> ConsoleArguments.parse("--source"))
                .isInstanceOf(UsageException.class).hasMessageContaining("needs a value");
        assertThatThrownBy(() -> ConsoleArguments.parse("--trigger=hourly"))
                .isInstanceOf(UsageException.class).hasMessageContaining("scheduled");
        assertThatThrownBy(() -> ConsoleArguments.parse("--limit=0"))
                .isInstanceOf(UsageException.class).hasMessageContaining("positive");
        assertThatThrownBy(() -> ConsoleArguments.parse("--dry-run"))
                .isInstanceOf(UsageException.class).hasMessageContaining("Unknown option --dry-run");
        assertThatThrownBy(() -> ConsoleArguments.parse("reindex"))
                .isInstanceOf(UsageException.class).hasMessageContaining("Unknown command");
        assertThatThrownBy(() -> ConsoleArguments.parse("ingest", "extra"))
                .isInstanceOf(UsageException.class).hasMessageContaining("Unexpected argument");
        assertThatThrownBy(() -> ConsoleArguments.parse("--quiet", "--verbose"))
                .isInstanceOf(UsageException.class);
        assertThatThrownBy(() -> ConsoleArguments.parse("status", "--source=" + UUID.randomUUID()))
                .isInstanceOf(UsageException.class);
    }
}
