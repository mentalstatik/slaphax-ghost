package slaphax.module.property.impl;

import slaphax.gui.click.impl.PropertyComponent;
import slaphax.module.property.Property;
import slaphax.utils.render.RenderInfo;

public class StringProperty extends Property<String> {

    public StringProperty(String value) { super(value); }

    @Override
    public PropertyComponent<StringProperty> createComponent() {
        return new PropertyComponent<StringProperty>(this) {
            @Override
            protected boolean interactive() {
                return false;
            }

            @Override
            protected float labelRight() {
                return x2;
            }

            @Override
            protected float draw(RenderInfo ri) {
                return height;
            }
        };
    }
}
