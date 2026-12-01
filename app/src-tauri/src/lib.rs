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

fn log_file_path(local_app_data: Option<&Path>, temp: Option<&Path>) -> PathBuf {
    if let Some(base) = local_app_data {
        return base.join(APP_DIR).join("logs").join("startup.log");
    }
    if let Some(base) = temp {
        return base.join(APP_DIR).join("logs").join("startup.log");
    }
    PathBuf::from("startup.log")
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
    let log_path = log_file_path(local_app_data.as_deref(), temp.as_deref());

    append_log(
        &log_path,
        &format!(
            "startup begin version={} log={}",
            env!("CARGO_PKG_VERSION"),
            log_path.display()
        ),
    );

    let (mut data_dir, mut source) = resolve_webview_dir(
        override_dir.as_deref(),
        local_app_data.as_deref(),
        temp.as_deref(),
    );
    if let Err(err) = fs::create_dir_all(&data_dir) {
        append_log(
            &log_path,
            &format!("webview dir unavailable path={} err={err}", data_dir.display()),
        );
        let fallback = temp
            .clone()
            .unwrap_or_else(|| PathBuf::from("."))
            .join(APP_DIR)
            .join("WebView2");
        let _ = fs::create_dir_all(&fallback);
        data_dir = fallback;
        source = "temp-fallback";
    }
    append_log(
        &log_path,
        &format!("webview dir={} source={source}", data_dir.display()),
    );
    std::env::set_var("WEBVIEW2_USER_DATA_FOLDER", &data_dir);

    let panic_log = log_path.clone();
    std::panic::set_hook(Box::new(move |info| {
        append_log(&panic_log, &format!("panic: {info}"));
        eprintln!("{info}");
    }));

    let setup_log = log_path.clone();
    let result = tauri::Builder::default()
        .setup(move |_app| {
            append_log(&setup_log, "setup ok");
            Ok(())
        })
        .run(tauri::generate_context!());

    match result {
        Ok(()) => append_log(&log_path, "run exited cleanly"),
        Err(err) => {
            append_log(&log_path, &format!("run failed: {err}"));
            std::panic::panic_any(err);
        }
    }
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
        let local = log_file_path(Some(Path::new("C:/Users/u/AppData/Local")), None);
        assert!(local.ends_with("EchoBook/logs/startup.log"));
        let temp = log_file_path(None, Some(Path::new("C:/Temp")));
        assert!(temp.starts_with("C:/Temp"));
    }
}
