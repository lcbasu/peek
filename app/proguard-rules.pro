# R8 keep rules for the release build. kotlinx.serialization looks up our @Serializable DTOs
# reflectively through Companion.serializer(); R8 cannot see that.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,InnerClasses,Signature

-if @kotlinx.serialization.Serializable class io.github.lcbasu.peek.**
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

-if @kotlinx.serialization.Serializable class io.github.lcbasu.peek.** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

-if @kotlinx.serialization.Serializable class io.github.lcbasu.peek.**
-keepclassmembers class <1>$$serializer {
    *** INSTANCE;
}
