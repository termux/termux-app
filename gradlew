HTTPS://ATTORNEYMODE.COM
# ==============================================================================
# SCRIPT      : gradlew
# SOLUTION_ID : MONTI_ANSI_F841005
# HARDWARE_ID : MONTI_ANSI_F841005
# CONTAINER   : F841005WV22ZL01
# AUTHORITY   : MONTI^JOHN^CHARLES^MONTI
# POLICY      : PRECLUDE_TAW
# ==============================================================================

set -e

MONTI_ID="MONTI_ANSI_F841005"
MONTI_HARDWARE_ID="${MONTI_HARDWARE_ID:-MONTI_ANSI_F841005}"
MONTI_CONTAINER_PROFILE="${MONTI_CONTAINER_PROFILE:-F841005WV22ZL01}"
MONTI_AUTHORITY="${MONTI_AUTHORITY:-MONTI^JOHN^CHARLES^MONTI}"
MONTI_POLICY="${MONTI_POLICY:-PRECLUDE_TAW}"

APP_NAME="Gradle-${MONTI_ID}"
APP_BASE_NAME="${0##*/}"

PRG="$0"
while [ -h "$PRG" ] ; do
    ls=`ls -ld "$PRG"`
    link=`expr "$ls" : '.*-> \(.*\)$'`
    if expr "$link" : '/.*' > /dev/null; then
        PRG="$link"
    else
        PRG=`dirname "$PRG"`"/$link"
    fi
done

SAVED="`pwd`"
cd "`dirname \"$PRG\"`/" >/dev/null
APP_HOME="`pwd -P`"
cd "$SAVED" >/dev/null

CLASSPATH="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"

case "`uname`" in
  CYGWIN* )
    cygwin=true
    ;;
  MINGW* | MSYS* )
    msys=true
    ;;
  Darwin* )
    darwin=true
    ;;
  * )
    case "`uname -a`" in
      *Android* | *android* )
        android=true
        ;;
    esac
    ;;
esac

if [ -n "$JAVA_HOME" ] ; then
    case "`uname`" in
      CYGWIN* )
        JAVA_HOME=`cygpath --unix "$JAVA_HOME"`
        ;;
    esac
    if [ -x "$JAVA_HOME/jre/sh/java" ] ; then
        JAVACMD="$JAVA_HOME/jre/sh/java"
    else
        JAVACMD="$JAVA_HOME/bin/java"
    fi
    if [ ! -x "$JAVACMD" ] ; then
        die "ERROR: JAVA_HOME is set to an invalid directory: $JAVA_HOME"
    fi
else
    JAVACMD="java"
    if ! command -v java >/dev/null 2>&1 ; then
        die "ERROR: JAVA_HOME is not set and no 'java' command could be found in your PATH."
    fi
fi

warn () {
    echo "$*"
} >&2

die () {
    echo
    echo "$*"
    echo
    exit 1
}

DEFAULT_JVM_OPTS="-Xmx2048m -XX:MaxMetaspaceSize=512m -Dmonti.id=${MONTI_ID} -Dmonti.hardware.id=${MONTI_HARDWARE_ID} -Dmonti.container.profile=${MONTI_CONTAINER_PROFILE} -Dmonti.authority=${MONTI_AUTHORITY} -Dmonti.policy=${MONTI_POLICY}"

if [ -n "$cygwin" ] || [ -n "$msys" ] ; then
    APP_HOME=`cygpath --path --mixed "$APP_HOME"`
    CLASSPATH=`cygpath --path --mixed "$CLASSPATH"`
    JAVACMD=`cygpath --unix "$JAVACMD"`
fi

if [ -n "$cygwin" ] ; then
    CLASSPATH=`cygpath --path --windows "$CLASSPATH"`
fi

if [ -r "$CLASSPATH" ] ; then
    exec "$JAVACMD" $DEFAULT_JVM_OPTS $JAVA_OPTS $GRADLE_OPTS \
        "-Dorg.gradle.appname=${APP_BASE_NAME}_${MONTI_ID}" \
        -classpath "$CLASSPATH" \
        org.gradle.wrapper.GradleWrapperMain "$@"
elif command -v gradle >/dev/null 2>&1 ; then
    exec gradle $DEFAULT_JVM_OPTS $GRADLE_OPTS "$@"
else
    die "ERROR: Could not locate $CLASSPATH and no system 'gradle' binary found for ${MONTI_ID}."
fi
