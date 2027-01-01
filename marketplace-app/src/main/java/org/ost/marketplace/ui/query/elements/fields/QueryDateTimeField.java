package org.ost.marketplace.ui.query.elements.fields;

import com.vaadin.flow.component.customfield.CustomField;
import com.vaadin.flow.component.datepicker.DatePicker;
import com.vaadin.flow.component.orderedlayout.FlexComponent.Alignment;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.timepicker.TimePicker;
import lombok.NonNull;
import org.ost.marketplace.ui.query.utils.TimeZoneUtil;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

import static org.ost.marketplace.ui.query.utils.HighlighterUtil.setDefaultBorder;

/** Date and time pickers combined into one value; a missing time defaults to start or end of day. */
public class QueryDateTimeField extends CustomField<LocalDateTime> {

    // The database keeps microseconds; a nanosecond value would round up to the next day's midnight.
    static final LocalTime END_OF_DAY = LocalTime.of(23, 59, 59, 999_999_000);

    private final boolean isEnd;

    private final DatePicker datePicker = new DatePicker();
    private final TimePicker timePicker = new TimePicker();

    public QueryDateTimeField(@NonNull String datePlaceholder, @NonNull String timePlaceholder, boolean isEnd, @NonNull String testId) {
        this.isEnd = isEnd;

        datePicker.setClearButtonVisible(true);
        timePicker.setClearButtonVisible(true);
        datePicker.setPlaceholder(datePlaceholder);
        timePicker.setPlaceholder(timePlaceholder);

        datePicker.addClassName("query-datetime-date");
        datePicker.setTestId(testId);
        timePicker.addClassName("query-datetime-time");

        setDefaultBorder(datePicker);
        setDefaultBorder(timePicker);

        HorizontalLayout layout = new HorizontalLayout(datePicker, timePicker);
        layout.setAlignItems(Alignment.BASELINE);
        layout.addClassName("query-datetime-layout");

        add(layout);
    }

    @Override
    protected LocalDateTime generateModelValue() {
        LocalDate date = datePicker.getValue();
        LocalTime time = timePicker.getValue();

        if (date == null && time != null) {
            date = LocalDate.now(ZoneId.of(TimeZoneUtil.getClientTimeZoneId()));
        }

        if (time == null && date != null) {
            time = isEnd ? END_OF_DAY : LocalTime.MIN;
        }

        if (date == null) {
            return null;
        }

        return LocalDateTime.of(date, time);
    }

    @Override
    protected void setPresentationValue(LocalDateTime ldt) {
        if (ldt == null) {
            datePicker.clear();
            timePicker.clear();
        } else {
            datePicker.setValue(ldt.toLocalDate());
            timePicker.setValue(ldt.toLocalTime());
        }
    }
}
