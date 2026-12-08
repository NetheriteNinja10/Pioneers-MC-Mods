package org.pioneers.utility.core;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** A config field that shows up in the menu. Numbers use min/max/step; ints holding ARGB set colour. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface Opt {
    String value();

    float min() default 0;

    float max() default 1;

    float step() default 0.05f;

    boolean colour() default false;

    String note() default "";

    /** the largest value that can be typed, past the slider's max; 0 means no practical limit */
    float hard() default 0;
}
