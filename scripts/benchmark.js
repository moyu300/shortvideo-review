// k6 读接口压测脚本：分类树缓存、统计概览、视频分页
// 仅衡量后台读路径性能，不代表审核流水线吞吐；审核吞吐需按任务完成数单独统计。
// 使用前安装 k6: https://k6.io/docs/get-started/installation/
// 示例:
//   k6 run -e BASE_URL=http://localhost:8080 -e VUS=50 -e DURATION=30s scripts/benchmark.js
import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const USERNAME = __ENV.APP_USERNAME || 'smoke';
const PASSWORD = __ENV.APP_PASSWORD || '123456';
const VUS = Number(__ENV.VUS || 20);
const DURATION = __ENV.DURATION || '20s';

export const options = {
  scenarios: {
    category_tree: {
      executor: 'constant-vus',
      vus: VUS,
      duration: DURATION,
      exec: 'categoryTree',
    },
    stats_overview: {
      executor: 'constant-vus',
      vus: VUS,
      duration: DURATION,
      exec: 'statsOverview',
    },
    video_page: {
      executor: 'constant-vus',
      vus: VUS,
      duration: DURATION,
      exec: 'videoPage',
    },
  },
  thresholds: {
    'http_req_duration{scenario:category_tree}': ['p(95)<50'],
    'http_req_duration{scenario:stats_overview}': ['p(95)<50'],
    'http_req_duration{scenario:video_page}': ['p(95)<100'],
  },
};

export function setup() {
  const response = http.post(
    `${BASE_URL}/auth/login`,
    JSON.stringify({ username: USERNAME, password: PASSWORD }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  check(response, { 'login ok': (r) => r.status === 200 });
  return { token: response.json('data.accessToken') };
}

function authHeaders(token) {
  return { headers: { Authorization: `Bearer ${token}` } };
}

export function categoryTree(data) {
  const response = http.get(`${BASE_URL}/admin/category/tree`, authHeaders(data.token));
  check(response, { 'category tree ok': (r) => r.status === 200 });
  sleep(0.05);
}

export function statsOverview(data) {
  const response = http.get(`${BASE_URL}/admin/stats/overview`, authHeaders(data.token));
  check(response, { 'stats overview ok': (r) => r.status === 200 });
  sleep(0.05);
}

export function videoPage(data) {
  const response = http.get(
    `${BASE_URL}/admin/video/page?pageNum=1&pageSize=10`,
    authHeaders(data.token)
  );
  check(response, { 'video page ok': (r) => r.status === 200 });
  sleep(0.05);
}
