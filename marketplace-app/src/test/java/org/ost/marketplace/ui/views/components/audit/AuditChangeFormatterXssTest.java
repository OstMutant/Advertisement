package org.ost.marketplace.ui.views.components.audit;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.dom.Element;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.i18n.InstantFormatter;
import org.ost.orchestrator.services.AuditQueryService;
import org.ost.platform.advertisement.dto.AdvertisementSnapshotDto;
import org.ost.platform.core.model.ChangeEntry;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.providerprofile.dto.ProviderProfileSnapshotDto;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

/** A history value reaches the page as text, never as markup, on every rendering path. */
class AuditChangeFormatterXssTest {

    private static final String PAYLOAD = "<img src=x onerror=alert(1)>";
    private static final String ATTRIBUTE_PAYLOAD = "\" onmouseover=\"alert(1)\" autofocus=\"";
    private static final String LITERAL_TEXT = "a < b && c > d &amp; e";
    private static final String CSS = "activity-feed-changes";

    private AuditChangeFormatter formatter;
    private AuditTimelineRowRenderer renderer;

    @BeforeEach
    void setUp() {
        I18nService i18n = mock(I18nService.class, withSettings().defaultAnswer(CALLS_REAL_METHODS));
        doAnswer(inv -> {
            Object[] args = inv.getArguments();
            Object[] rest = Arrays.copyOfRange(args, 1, args.length);
            return inv.getArgument(0, String.class) + ":" + Stream.of(rest).map(String::valueOf).collect(Collectors.joining("|"));
        }).when(i18n).get(anyString(), any(Object[].class));
        formatter = new AuditChangeFormatter(i18n);
        renderer  = new AuditTimelineRowRenderer(i18n, mock(InstantFormatter.class), formatter, mock(AuditQueryService.class));
    }

    static Stream<Arguments> entriesCarryingText() {
        String collapsible = PAYLOAD + "x".repeat(AuditChangeFormatter.VALUE_COLLAPSE_THRESHOLD);
        String truncated = PAYLOAD + "y".repeat(700);
        return Stream.of(
                arguments(named("new value", new ChangeEntry.FieldChange("title", "old", PAYLOAD)), PAYLOAD),
                arguments(named("previous value", new ChangeEntry.FieldChange("title", PAYLOAD, "new")), PAYLOAD),
                arguments(named("long collapsible value", new ChangeEntry.FieldChange("title", null, collapsible)), PAYLOAD),
                arguments(named("value over the truncation limit", new ChangeEntry.FieldChange("title", null, truncated)), PAYLOAD),
                arguments(named("quote and attribute payload", new ChangeEntry.FieldChange("name", null, ATTRIBUTE_PAYLOAD)), ATTRIBUTE_PAYLOAD),
                arguments(named("plain text with angle brackets and an ampersand", new ChangeEntry.FieldChange("title", null, LITERAL_TEXT)), LITERAL_TEXT),
                arguments(named("file name as the new value", new ChangeEntry.MediaChange("a.png", PAYLOAD)), PAYLOAD),
                arguments(named("file name as the previous value", new ChangeEntry.MediaChange(PAYLOAD, "b.png")), PAYLOAD),
                arguments(named("list item", new ChangeEntry.ListChange("categories", List.of(),
                        List.of(new ChangeEntry.ListChange.Item(PAYLOAD, false)))), PAYLOAD),
                arguments(named("struck list item", new ChangeEntry.ListChange("categories", List.of(),
                        List.of(new ChangeEntry.ListChange.Item(PAYLOAD, true)))), PAYLOAD));
    }

    @ParameterizedTest
    @MethodSource("entriesCarryingText")
    void entryValueIsText(ChangeEntry entry, String expectedText) {
        Div container = new Div();
        formatter.buildEntryInto(container, entry, CSS, false);

        assertShownAsText(container, expectedText);
    }

    @Test
    void mediaStateSummaryIsText() {
        Supplier<String> mediaState = () -> PAYLOAD;
        Div container = ReflectionTestUtils.invokeMethod(renderer, "buildEntityChangesDiv",
                List.<ChangeEntry>of(), null, CSS, mediaState, EntityType.ADVERTISEMENT);

        assertShownAsText(container, PAYLOAD);
    }

    static Stream<Arguments> richTextFields() {
        return Stream.of(
                arguments(named("advertisement description", AdvertisementSnapshotDto.Fields.description), EntityType.ADVERTISEMENT),
                arguments(named("provider profile about", ProviderProfileSnapshotDto.Fields.about), EntityType.PROVIDER_PROFILE));
    }

    @ParameterizedTest
    @MethodSource("richTextFields")
    void richTextFieldIsShownAsItsVisibleTextWithoutAnyElement(String field, EntityType entityType) {
        String html = "<p>Hello <b>there</b></p><img src=x onerror=alert(1)>";
        Div container = ReflectionTestUtils.invokeMethod(renderer, "buildEntityChangesDiv",
                List.<ChangeEntry>of(new ChangeEntry.FieldChange(field, null, html)), null, CSS, null, entityType);

        assertThat(container.getElement().getTextRecursively()).contains("Hello there").doesNotContain("<");
        assertThat(tags(container)).doesNotContain("img", "p", "b", "script");
    }

    private static void assertShownAsText(Div container, String expectedText) {
        List<Element> all = allElements(container);

        assertThat(all).allSatisfy(element -> assertThat(element.getProperty("innerHTML", "")).isEmpty());
        assertThat(tags(container)).doesNotContain("img", "script");
        assertThat(container.getElement().getTextRecursively()).contains(expectedText);
    }

    private static List<String> tags(Div container) {
        return allElements(container).stream().filter(e -> !e.isTextNode()).map(Element::getTag).toList();
    }

    private static List<Element> allElements(Div container) {
        return descendants(container.getElement()).toList();
    }

    private static Stream<Element> descendants(Element element) {
        return Stream.concat(Stream.of(element), element.getChildren().flatMap(AuditChangeFormatterXssTest::descendants));
    }
}
