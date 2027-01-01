//! uinputd W H: pantalla tactil virtual via /dev/uinput. Sin crates externas.
use std::io::{self, BufRead, Write};

#[derive(Debug, PartialEq)]
pub enum Cmd {
    Tap(i32, i32),
    Swipe(i32, i32, i32, i32, u32),
    Quit,
}

const MAX_COORD: i32 = 100_000;
const MAX_MS: u32 = 10_000;

fn num(s: &str) -> Result<i32, String> {
    let v: i32 = s.parse().map_err(|_| format!("bad number '{}'", s))?;
    if !(0..=MAX_COORD).contains(&v) {
        return Err(format!("out of range '{}'", s));
    }
    Ok(v)
}

pub fn parse_command(line: &str) -> Result<Cmd, String> {
    let t: Vec<&str> = line.split_whitespace().collect();
    match t.as_slice() {
        ["tap", x, y] => Ok(Cmd::Tap(num(x)?, num(y)?)),
        ["swipe", x1, y1, x2, y2, ms] => {
            let ms: u32 = ms.parse().map_err(|_| format!("bad number '{}'", ms))?;
            if ms > MAX_MS {
                return Err("ms too large".into());
            }
            Ok(Cmd::Swipe(num(x1)?, num(y1)?, num(x2)?, num(y2)?, ms))
        }
        ["quit"] => Ok(Cmd::Quit),
        [] => Err("empty".into()),
        [c, ..] if matches!(*c, "tap" | "swipe" | "quit") => Err("wrong arguments".into()),
        _ => Err("unknown command".into()),
    }
}

const O_NONBLOCK: i32 = 0o4000;
const O_RDWR: i32 = 2;

extern "C" {
    fn open(path: *const std::ffi::c_char, flags: i32, ...) -> i32;
    fn write(fd: i32, buf: *const std::ffi::c_void, n: usize) -> isize;
    fn ioctl(fd: i32, req: u64, ...) -> i32;
    fn close(fd: i32) -> i32;
    fn usleep(us: u32) -> i32;
}

// _IOC(dir, type, nr, size) como en linux/ioctl.h
const fn ioc(dir: u64, ty: u64, nr: u64, size: u64) -> u64 {
    (dir << 30) | (size << 16) | (ty << 8) | nr
}
const UI_DEV_CREATE: u64 = ioc(0, b'U' as u64, 1, 0);
const UI_DEV_DESTROY: u64 = ioc(0, b'U' as u64, 2, 0);
const UI_SET_EVBIT: u64 = ioc(1, b'U' as u64, 100, 4);
const UI_SET_KEYBIT: u64 = ioc(1, b'U' as u64, 101, 4);
const UI_SET_ABSBIT: u64 = ioc(1, b'U' as u64, 103, 4);
const UI_SET_PROPBIT: u64 = ioc(1, b'U' as u64, 110, 4);

const EV_SYN: u16 = 0;
const EV_KEY: u16 = 1;
const EV_ABS: u16 = 3;
const BTN_TOUCH: u16 = 0x14a;
const ABS_MT_SLOT: u16 = 0x2f;
const ABS_MT_POSITION_X: u16 = 0x35;
const ABS_MT_POSITION_Y: u16 = 0x36;
const ABS_MT_TRACKING_ID: u16 = 0x39;
const ABS_MT_PRESSURE: u16 = 0x3a;
const INPUT_PROP_DIRECT: i32 = 1;

const ABS_CNT: usize = 64;
// struct uinput_user_dev: name[80] + input_id(8) + ff_effects_max(4) + 4 * i32[64]
const USER_DEV_SIZE: usize = 80 + 8 + 4 + 4 * ABS_CNT * 4;
// struct input_event en 64 bits: timeval(16) + type(2) + code(2) + value(4)
const EVENT_SIZE: usize = 24;

fn build_user_dev(w: i32, h: i32) -> Vec<u8> {
    let mut b = vec![0u8; USER_DEV_SIZE];
    let name = b"skipads-touch";
    b[..name.len()].copy_from_slice(name);
    b[80..82].copy_from_slice(&3u16.to_ne_bytes()); // BUS_USB
    b[82..84].copy_from_slice(&0x1u16.to_ne_bytes());
    b[84..86].copy_from_slice(&0x1u16.to_ne_bytes());
    b[86..88].copy_from_slice(&1u16.to_ne_bytes());
    let base = 92;
    let mut set = |arr: usize, code: u16, v: i32| {
        let off = base + arr * ABS_CNT * 4 + code as usize * 4;
        b[off..off + 4].copy_from_slice(&v.to_ne_bytes());
    };
    // arrays: 0 absmax, 1 absmin
    set(0, ABS_MT_SLOT, 9);
    set(0, ABS_MT_TRACKING_ID, 65535);
    set(0, ABS_MT_POSITION_X, w - 1);
    set(0, ABS_MT_POSITION_Y, h - 1);
    set(0, ABS_MT_PRESSURE, 255);
    b
}

fn event(t: u16, c: u16, v: i32) -> [u8; EVENT_SIZE] {
    let mut e = [0u8; EVENT_SIZE];
    e[16..18].copy_from_slice(&t.to_ne_bytes());
    e[18..20].copy_from_slice(&c.to_ne_bytes());
    e[20..24].copy_from_slice(&v.to_ne_bytes());
    e
}

struct Dev {
    fd: i32,
    tid: i32,
}

impl Dev {
    fn create(w: i32, h: i32) -> Result<Dev, String> {
        let mut fd = -1;
        for p in [&b"/dev/uinput\0"[..], &b"/dev/input/uinput\0"[..]] {
            fd = unsafe { open(p.as_ptr() as *const std::ffi::c_char, O_RDWR | O_NONBLOCK) };
            if fd >= 0 {
                break;
            }
        }
        if fd < 0 {
            return Err("open uinput failed".into());
        }
        let d = Dev { fd, tid: 0 };
        let setup = || -> Result<(), String> {
            for (req, v) in [
                (UI_SET_EVBIT, EV_KEY as i32),
                (UI_SET_EVBIT, EV_ABS as i32),
                (UI_SET_KEYBIT, BTN_TOUCH as i32),
                (UI_SET_ABSBIT, ABS_MT_SLOT as i32),
                (UI_SET_ABSBIT, ABS_MT_TRACKING_ID as i32),
                (UI_SET_ABSBIT, ABS_MT_POSITION_X as i32),
                (UI_SET_ABSBIT, ABS_MT_POSITION_Y as i32),
                (UI_SET_ABSBIT, ABS_MT_PRESSURE as i32),
                (UI_SET_PROPBIT, INPUT_PROP_DIRECT),
            ] {
                if unsafe { ioctl(fd, req, v) } < 0 {
                    return Err("ioctl set failed".into());
                }
            }
            let ud = build_user_dev(w, h);
            if unsafe { write(fd, ud.as_ptr() as *const std::ffi::c_void, ud.len()) } != ud.len() as isize {
                return Err("write user_dev failed".into());
            }
            if unsafe { ioctl(fd, UI_DEV_CREATE) } < 0 {
                return Err("UI_DEV_CREATE failed".into());
            }
            Ok(())
        };
        if let Err(e) = setup() {
            unsafe { close(fd) };
            return Err(e);
        }
        Ok(d)
    }

    fn emit(&self, t: u16, c: u16, v: i32) -> Result<(), String> {
        let e = event(t, c, v);
        let n = unsafe { write(self.fd, e.as_ptr() as *const std::ffi::c_void, e.len()) };
        if n != e.len() as isize {
            return Err("write event failed".into());
        }
        Ok(())
    }

    fn syn(&self) -> Result<(), String> {
        self.emit(EV_SYN, 0, 0)
    }

    fn pos(&self, x: i32, y: i32) -> Result<(), String> {
        self.emit(EV_ABS, ABS_MT_POSITION_X, x)?;
        self.emit(EV_ABS, ABS_MT_POSITION_Y, y)
    }

    fn down(&mut self, x: i32, y: i32) -> Result<(), String> {
        self.tid = (self.tid + 1) & 0xffff;
        self.emit(EV_ABS, ABS_MT_SLOT, 0)?;
        self.emit(EV_ABS, ABS_MT_TRACKING_ID, self.tid)?;
        self.pos(x, y)?;
        self.emit(EV_ABS, ABS_MT_PRESSURE, 100)?;
        self.emit(EV_KEY, BTN_TOUCH, 1)?;
        self.syn()
    }

    fn up(&self) -> Result<(), String> {
        self.emit(EV_ABS, ABS_MT_TRACKING_ID, -1)?;
        self.emit(EV_KEY, BTN_TOUCH, 0)?;
        self.syn()
    }

    fn run(&mut self, c: &Cmd) -> Result<(), String> {
        match *c {
            Cmd::Tap(x, y) => {
                self.down(x, y)?;
                sleep_ms(12);
                self.up()
            }
            Cmd::Swipe(x1, y1, x2, y2, ms) => {
                self.down(x1, y1)?;
                let steps = (ms / 8).max(1) as i64;
                for i in 1..=steps {
                    sleep_ms(8);
                    let x = x1 as i64 + (x2 as i64 - x1 as i64) * i / steps;
                    let y = y1 as i64 + (y2 as i64 - y1 as i64) * i / steps;
                    self.pos(x as i32, y as i32)?;
                    self.syn()?;
                }
                self.up()
            }
            Cmd::Quit => Ok(()),
        }
    }
}

impl Drop for Dev {
    fn drop(&mut self) {
        unsafe {
            ioctl(self.fd, UI_DEV_DESTROY);
            close(self.fd);
        }
    }
}

fn sleep_ms(ms: u32) {
    unsafe { usleep(ms * 1000) };
}

fn main() {
    let args: Vec<String> = std::env::args().collect();
    let dims = if args.len() == 3 {
        match (args[1].parse::<i32>(), args[2].parse::<i32>()) {
            (Ok(w), Ok(h)) if w > 0 && h > 0 && w <= MAX_COORD && h <= MAX_COORD => Some((w, h)),
            _ => None,
        }
    } else {
        None
    };
    let (w, h) = match dims {
        Some(d) => d,
        None => {
            eprintln!("usage: uinputd W H");
            std::process::exit(2);
        }
    };
    let mut dev = match Dev::create(w, h) {
        Ok(d) => d,
        Err(e) => {
            eprintln!("{}", e);
            std::process::exit(1);
        }
    };
    sleep_ms(300);
    let out = io::stdout();
    let mut out = out.lock();
    let _ = writeln!(out, "READY");
    let _ = out.flush();
    for line in io::stdin().lock().lines() {
        let line = match line {
            Ok(l) => l,
            Err(_) => break,
        };
        let reply = match parse_command(&line) {
            Ok(Cmd::Quit) => break,
            Ok(c) => match dev.run(&c) {
                Ok(()) => "OK".to_string(),
                Err(e) => format!("ERR {}", e),
            },
            Err(e) => format!("ERR {}", e),
        };
        if writeln!(out, "{}", reply).and_then(|_| out.flush()).is_err() {
            break;
        }
    }
    drop(dev);
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn valid() {
        assert_eq!(parse_command("tap 10 20"), Ok(Cmd::Tap(10, 20)));
        assert_eq!(parse_command("  tap   0 0 \r"), Ok(Cmd::Tap(0, 0)));
        assert_eq!(
            parse_command("swipe 1 2 3 4 300"),
            Ok(Cmd::Swipe(1, 2, 3, 4, 300))
        );
        assert_eq!(parse_command("quit"), Ok(Cmd::Quit));
    }

    #[test]
    fn malformed() {
        for l in ["", "   ", "tap", "tap 1", "tap a b", "tap 1.5 2", "swipe 1 2 3 4", "fly 1 2", "tap 1 2 3", "quit now"] {
            assert!(parse_command(l).is_err(), "{}", l);
        }
    }

    #[test]
    fn negative_and_huge() {
        assert!(parse_command("tap -1 5").is_err());
        assert!(parse_command("tap 99999999999999999999 1").is_err());
        assert!(parse_command("tap 100001 1").is_err());
        assert!(parse_command("swipe 1 2 3 4 -5").is_err());
        assert!(parse_command("swipe 1 2 3 4 10001").is_err());
        assert!(parse_command("swipe 1 2 3 4 99999999999").is_err());
    }

    #[test]
    fn layout() {
        assert_eq!(UI_DEV_CREATE, 0x5501);
        assert_eq!(UI_DEV_DESTROY, 0x5502);
        assert_eq!(UI_SET_EVBIT, 0x40045564);
        assert_eq!(UI_SET_PROPBIT, 0x4004556e);
        assert_eq!(USER_DEV_SIZE, 1116);
        let b = build_user_dev(1080, 2408);
        let off = 92 + ABS_MT_POSITION_X as usize * 4;
        assert_eq!(i32::from_ne_bytes(b[off..off + 4].try_into().unwrap()), 1079);
    }
}
