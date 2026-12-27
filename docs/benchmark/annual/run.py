"""Run after ./mvnw package. Requires Python 3.10+, JDK 17, mysqld and mysql 8 on PATH.
Creates a private temporary MySQL instance on loopback. Never reads application credentials.
"""
import json
import os
import platform
from pathlib import Path
import socket
import subprocess
import tempfile
import time
import xml.etree.ElementTree as ET
from zipfile import ZipFile


HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
TARGET = ROOT / "target"


def benchmark(base, port, sql, version):
    jars = list(TARGET.glob("first-springboot-*.jar"))
    if len(jars) != 1:
        raise RuntimeError("Build one executable jar with ./mvnw package first")
    with ZipFile(jars[0]) as jar:
        for name in jar.namelist():
            if name.startswith(("BOOT-INF/lib/", "BOOT-INF/classes/")):
                jar.extract(name, base)
    classes = base / "BOOT-INF/classes"
    sql((classes / "db/init_music.sql").read_text(encoding="utf-8"))
    sql((HERE / "fixture.sql").read_text(encoding="utf-8"))
    sql("USE music; ANALYZE TABLE song_play_session, song_play_event, song_play_hour, song")
    stmt = ET.parse(classes / "mapper/AnnualListeningMapper.xml").find("select").text
    query = stmt.replace("#{userId}", "101").replace("#{from}", "'2024-01-01'").replace("#{until}", "'2025-01-01'")
    (TARGET / "annual66-db" / "plan.txt").write_text(sql("USE music; EXPLAIN " + query), encoding="utf-8")
    result = base / "results.json"
    cp = os.pathsep.join([str(classes), str(base / "BOOT-INF/lib/*")])
    subprocess.run(["java", "-cp", cp, str(HERE / "AnnualBenchmark.java"),
                    str(port), str(base / "data"), str(result)], check=True, timeout=480)
    report = json.loads(result.read_text(encoding="utf-8"))
    report.update(mysql=version, os=platform.platform(), architecture=platform.machine())
    output = json.dumps(report, indent=2)
    (TARGET / "annual66-db" / "results.json").write_text(output + "\n", encoding="utf-8")
    print(output)


def main():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
    work = TARGET / "annual66-db"
    work.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=work) as temp:
        base = Path(temp)
        data = base / "data"
        server = ["mysqld", "--no-defaults", f"--datadir={data}", f"--log-error={base / 'mysql.log'}"]

        def sql(statement):
            cmd = ["mysql", "--no-defaults", "--host=127.0.0.1", "--protocol=tcp", f"--port={port}",
                   "--user=root", "--batch", "--raw", "--skip-column-names",
                   "--default-character-set=utf8mb4", "--connect-timeout=2"]
            return subprocess.run(cmd, input=statement, encoding="utf-8", capture_output=True,
                                  check=True, timeout=60).stdout

        subprocess.run(server + ["--initialize-insecure"], check=True, timeout=90)
        with subprocess.Popen(server + [f"--port={port}", "--bind-address=127.0.0.1", "--mysqlx=OFF"],
                              creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)) as mysql:
            try:
                for _ in range(50):
                    if mysql.poll() is not None:
                        raise RuntimeError((base / "mysql.log").read_text())
                    try:
                        directory, version = sql("SELECT @@datadir, VERSION()").strip().split("\t")
                        break
                    except subprocess.CalledProcessError:
                        time.sleep(0.3)
                else:
                    raise RuntimeError("Isolated MySQL did not start")
                if Path(directory).resolve() != data.resolve():
                    raise RuntimeError("Refusing non-fixture database")
                benchmark(base, port, sql, version)
            except subprocess.CalledProcessError as error:
                if error.stderr:
                    print(error.stderr)
                raise
            finally:
                if mysql.poll() is None:
                    try:
                        if Path(sql("SELECT @@datadir").strip()).resolve() == data.resolve():
                            sql("SHUTDOWN")
                        mysql.wait(timeout=15)
                    finally:
                        if mysql.poll() is None:
                            mysql.terminate()


if __name__ == "__main__":
    main()
