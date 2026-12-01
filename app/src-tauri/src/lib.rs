use std::fs::{self, OpenOptions};
use std::io::Write;
use std::path::{Path, PathBuf};
use std::time::{SystemTime, UNIX_EPOCH};

const APP_DIR: &str = "EchoBook";

fn resolve_webview_dir(
    override_dir: Option<&Path>,
    local_app_data: Option<&Path>,
    temp: Option<&Path>,
) -> (PathBuf, &'static str) {
    if let Some(path) = override_dir {
        return (path.to_path_buf(), "override");
    }
    if let Some(base) = local_app_data {
        return (base.join(APP_DIR).join("WebView2"), "localappdata");
    }
    if let Some(base) = temp {
        return (base.join(APP_DIR).join("WebView2"), "temp");
    }
    let cwd = std::env::current_dir().unwrap_or_else(|_| PathBuf::from("."));
    (cwd.join(".echobook").join("WebView2"), "cwd")
}

fn log_paths(local_app_data: Option<&Path>, temp: Option<&Path>) -> Vec<PathBuf> {
    let mut paths = Vec::new();
    if let Some(base) = local_app_data {
        paths.push(base.join(APP_DIR).join("logs").join("startup.log"));
    }
    if let Some(base) = temp {
        paths.push(base.join(APP_DIR).join("logs").join("startup.log"));
    }
    if let Ok(exe) = std::env::current_exe() {
        if let Some(dir) = exe.parent() {
            paths.push(dir.join("startup.log"));
        }
    }
    if paths.is_empty() {
        paths.push(PathBuf::from("startup.log"));
    }
    paths
}

fn log_all(paths: &[PathBuf], message: &str) {
    for path in paths {
        append_log(path, message);
    }
}

fn append_log(path: &Path, message: &str) {
    if let Some(parent) = path.parent() {
        let _ = fs::create_dir_all(parent);
    }
    let secs = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0);
    if let Ok(mut file) = OpenOptions::new().create(true).append(true).open(path) {
        let _ = writeln!(file, "{secs} {message}");
    }
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let override_dir = std::env::var_os("ECHOBOOK_WEBVIEW_DATA_DIR").map(PathBuf::from);
    let local_app_data = std::env::var_os("LOCALAPPDATA").map(PathBuf::from);
    let temp = std::env::var_os("TEMP").map(PathBuf::from);
    let paths = log_paths(local_app_data.as_deref(), temp.as_deref());

    log_all(
        &paths,
        &format!(
            "startup begin version={} logs={:?}",
            env!("CARGO_PKG_VERSION"),
            paths
        ),
    );

    let (first_dir, source) = resolve_webview_dir(
        override_dir.as_deref(),
        local_app_data.as_deref(),
        temp.as_deref(),
    );
    log_all(
        &paths,
        &format!("webview dir={} source={source}", first_dir.display()),
    );

    let hook_paths = paths.clone();
    std::panic::set_hook(Box::new(move |info| {
        log_all(&hook_paths, &format!("panic: {info}"));
        eprintln!("{info}");
    }));

    let secs = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0);

    let mut data_dir = first_dir;
    for attempt in 1..=2 {
        if attempt == 2 {
            data_dir = data_dir.with_file_name(format!("WebView2-retry-{secs}"));
            log_all(
                &paths,
                &format!("retry with fresh webview dir={}", data_dir.display()),
            );
        }
        if let Err(err) = fs::create_dir_all(&data_dir) {
            log_all(
                &paths,
                &format!(
                    "webview dir unavailable attempt={attempt} path={} err={err}",
                    data_dir.display()
                ),
            );
            let fallback = temp
                .clone()
                .unwrap_or_else(|| PathBuf::from("."))
                .join(APP_DIR)
                .join("WebView2");
            let _ = fs::create_dir_all(&fallback);
            data_dir = fallback;
        }
        std::env::set_var("WEBVIEW2_USER_DATA_FOLDER", &data_dir);
        log_all(
            &paths,
            &format!("launch attempt={attempt} dir={}", data_dir.display()),
        );

        let setup_paths = paths.clone();
        let outcome = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            tauri::Builder::default()
                .setup(move |_app| {
                    log_all(&setup_paths, "setup ok");
                    Ok(())
                })
                .run(tauri::generate_context!())
        }));

        match outcome {
            Ok(Ok(())) => {
                log_all(&paths, "run exited cleanly");
                return;
            }
            Ok(Err(err)) => {
                log_all(&paths, &format!("run failed: {err}"));
            }
            Err(_) => {
                log_all(&paths, "run panicked");
            }
        }
    }

    log_all(&paths, "giving up after retry");
    std::process::exit(101);
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::{Path, PathBuf};

    #[test]
    fn webview_dir_prefers_override() {
        let (path, source) = resolve_webview_dir(
            Some(Path::new("D:/custom")),
            Some(Path::new("C:/Users/u/AppData/Local")),
            Some(Path::new("C:/Temp")),
        );
        assert_eq!(path, PathBuf::from("D:/custom"));
        assert_eq!(source, "override");
    }

    #[test]
    fn webview_dir_uses_local_app_data() {
        let (path, source) = resolve_webview_dir(
            None,
            Some(Path::new("C:/Users/u/AppData/Local")),
            Some(Path::new("C:/Temp")),
        );
        assert!(path.ends_with("EchoBook/WebView2"));
        assert!(path.starts_with("C:/Users/u/AppData/Local"));
        assert_eq!(source, "localappdata");
    }

    #[test]
    fn webview_dir_falls_back_to_temp() {
        let (path, source) = resolve_webview_dir(None, None, Some(Path::new("C:/Temp")));
        assert!(path.ends_with("EchoBook/WebView2"));
        assert!(path.starts_with("C:/Temp"));
        assert_eq!(source, "temp");
    }

    #[test]
    fn log_paths_stay_under_app_dir() {
        let paths = log_paths(Some(Path::new("C:/Users/u/AppData/Local")), Some(Path::new("C:/Temp")));
        assert!(paths[0].ends_with("EchoBook/logs/startup.log"));
        assert!(paths[1].starts_with("C:/Temp"));
        assert!(paths.len() >= 2);
    }
}
