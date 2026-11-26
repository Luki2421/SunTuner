#!/system/bin/sh
set -eu
PATH=/system/bin
export PATH
umask 077

fail() { printf 'ERROR %s\n' "$*" >&2; exit 1; }

[ "$(id -u)" = 0 ] || fail 'Zarządzanie logami awarii wymaga uprawnień root'
critical=/mnt/vendor/oplusreserve/media/log/criticalLog/persist/critical.log
vendor=/data/debugging/last_kmsg.txt
tool_root=/data/adb/sm8750-tuner

collect() {
    boot=$(cat /proc/sys/kernel/random/boot_id)
    printf 'CRASH_BOOT %s\n' "$boot"

    printf 'BEGIN reason\n'
    [ ! -r /proc/last_boot_reason ] || head -c 512 /proc/last_boot_reason
    printf '\n%s\n%s\n' "$(getprop sys.boot.reason)" "$(getprop ro.boot.bootreason)"
    printf 'END reason\n'

    if [ -r "$critical" ]; then
        printf 'BEGIN critical\n'
        tail -c 524288 "$critical" | awk '
            /^<kernel-panic-begin>/ { capture=1 }
            capture { print }
            /^<kernel-panic-end>/ { capture=0 }
        '
        printf 'END critical\n'
    fi

    uptime=$(cat /proc/uptime)
    cutoff=$(($(date +%s) - ${uptime%%.*} - 10))
    collected=0
    for p in /sys/fs/pstore/dmesg-ramoops* /sys/fs/pstore/console-ramoops* /proc/last_kmsg "$vendor"; do
        if [ "$collected" -ge 8 ]; then break; fi
        [ -r "$p" ] || continue
        digest=-
        if [ "$p" = "$vendor" ]; then
            modified=$(stat -c %Y "$p" 2>/dev/null) || continue
            [ "$modified" -ge "$cutoff" ] || continue
        fi
        if [ "$p" != /proc/last_kmsg ]; then
            sum=$(sha256sum "$p" 2>/dev/null) || continue
            digest=${sum%% *}
        fi
        printf 'BEGIN kernel:%s\nCRASH_HASH %s\n' "${p##*/}" "$digest"
        tail -c 98304 "$p" 2>/dev/null || true
        printf '\nEND kernel:%s\n' "${p##*/}"
        collected=$((collected + 1))
    done
}

delete_kernel() {
    [ "$#" = 2 ] || fail 'Nieprawidłowe parametry logu jądra'
    name=$1
    digest=$2
    case "$name" in
        dmesg-ramoops*|console-ramoops*)
            case "$name" in *[!a-zA-Z0-9_.-]*) fail 'Nieprawidłowa nazwa logu' ;; esac
            path=/sys/fs/pstore/$name
            ;;
        last_kmsg.txt) path=$vendor ;;
        *) fail 'To źródło logów nie obsługuje usuwania' ;;
    esac
    case "$digest" in *[!a-f0-9]*) fail 'Nieprawidłowa suma kontrolna logu' ;; esac
    [ "${#digest}" = 64 ] || fail 'Nieprawidłowa suma kontrolna logu'
    [ ! -L "$path" ] || fail 'Ścieżka logu się zmieniła, odśwież i spróbuj ponownie'
    [ -e "$path" ] || return 0
    sum=$(sha256sum "$path") || fail "Nie można zweryfikować $name"
    [ "${sum%% *}" = "$digest" ] || return 0
    unlink "$path" || fail "System odmówił usunięcia $name"
    [ ! -e "$path" ] || fail "Nie można potwierdzić usunięcia $name"
}

delete_critical() {
    case "$#" in
        0) ;;
        2)
            wanted_date=$1; wanted_marker=$2
            [ "${#wanted_date}" = 19 ] || fail 'Nieprawidłowy czas wpisu awarii'
            case "$wanted_marker" in kernel_panic*) ;; *) fail 'Nieprawidłowy znacznik wpisu awarii' ;; esac
            ;;
        *) fail 'Nieprawidłowe parametry logu producenta' ;;
    esac
    [ ! -L "$critical" ] || fail 'Ścieżka logu producenta się zmieniła'
    [ -e "$critical" ] || return 0
    [ -f "$critical" ] || fail 'Log producenta nie jest zwykłym plikiem'

    exec 9<"$critical"
    flock -n -x 0 <&9 || fail 'Log producenta jest w użyciu, spróbuj później'
    sig=$(stat -Lc '%d:%i:%s:%y:%z' "/proc/$$/fd/9") || fail 'Nie można odczytać stanu pliku logu producenta'
    result=$(mktemp "${critical%/*}/.suntuner-crash.XXXXXX") || fail 'Nie można przygotować aktualizacji logu urządzenia'
    filter=
    trap 'unlink "$result" 2>/dev/null || true; [ -z "$filter" ] || unlink "$filter" 2>/dev/null || true' EXIT

    mkdir -p "$tool_root" || fail 'Nie można przygotować katalogu narzędzi logów'
    filter=$(mktemp "$tool_root/crash-log-filter.XXXXXX") || fail 'Nie można przygotować filtra logów'
    cp "${0%/*}/crash_log_filter" "$filter" && chmod 700 "$filter" || fail 'Nie można załadować filtra logów'
    code=0
    "$filter" "$@" <&9 > "$result" || code=$?
    case "$code" in
        0) ;;
        3) return 0 ;;
        *) fail 'Nie można przefiltrować logu producenta, oryginał bez zmian' ;;
    esac

    ownership=$(stat -c '%u:%g' "$critical")
    mode=$(stat -c '%a' "$critical")
    label=$(ls -Zd "$critical")
    chown "$ownership" "$result" && chmod "$mode" "$result" && chcon "${label%% *}" "$result" ||
        fail 'Nie można zachować atrybutów logu producenta'
    sync || fail 'Zapis pliku tymczasowego logu producenta nieudany'
    if command -v lsof >/dev/null 2>&1; then
        holders=$(lsof -t "$critical" 9<&-) || fail 'Nie można sprawdzić, czy log producenta jest w użyciu'
        others=$(printf '%s\n' "$holders" | awk -v self="$$" 'NF && $0 != self')
        [ -z "$others" ] || fail 'Proces producenta używa logu, spróbuj później'
    fi
    [ "$(stat -c '%d:%i:%s:%y:%z' "$critical")" = "$sig" ] ||
        fail 'Log producenta jest aktualizowany, odśwież i spróbuj ponownie'
    mv -f "$result" "$critical" || fail 'System odmówił aktualizacji logu producenta'
}

action=${1:-collect}
[ "$#" = 0 ] || shift
case "$action" in
    collect) [ "$#" = 0 ] || fail 'Nieprawidłowe parametry logu'; collect ;;
    delete_critical) delete_critical "$@" ;;
    delete_kernel) delete_kernel "$@" ;;
    *) fail 'Nieprawidłowa operacja na logach' ;;
esac
