package org.ost.marketplace.ui.support;

import com.vaadin.flow.dom.Element;
import lombok.experimental.UtilityClass;

import java.util.List;
import java.util.stream.Stream;

/** Walks the element tree of a Vaadin component in tests. */
@UtilityClass
public class ElementTree {

    public static Stream<Element> descendants(Element element) {
        return Stream.concat(Stream.of(element), element.getChildren().flatMap(ElementTree::descendants));
    }

    public static List<Element> withClass(Element root, String cssClass) {
        return descendants(root).filter(e -> !e.isTextNode() && e.getClassList().contains(cssClass)).toList();
    }
}
