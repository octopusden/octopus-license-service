# Run from the repository root with the matching octopus-base checkout as the argument.
require 'yaml'
require 'tmpdir'
require 'open3'

caller_job = YAML.safe_load(File.read('.github/workflows/release.yml')).fetch('jobs').fetch('build')
workflow = '.github/workflows/common-java-gradle-release.yml'
ref = caller_job.fetch('uses').match(/\Aoctopusden\/octopus-base\/#{Regexp.escape(workflow)}@(v\d+\.\d+\.\d+)\z/)
abort 'Expected a versioned Gradle release workflow' unless ref
if ARGV == ['--ref']
  puts "ref=#{ref[1]}"
  exit
end

inputs = caller_job.fetch('with')
modules = %w[core client license-runner]
selectors = inputs.fetch('github-packages-publications')
abort 'Unexpected publications' unless selectors.split(',').sort == modules.map { |m| ":#{m}:maven" }.sort
abort 'Expected a hybrid Packages-only release' unless inputs['flow-type'] == 'hybrid' &&
  inputs['publish-to-nexus'] == false && inputs['github-packages-repository'] == 'octopusden/octopus-maven-packages'
abort 'Expected immediate registration' unless inputs['register-release-immediately'] == true

base = File.expand_path(ARGV.fetch(0))
scripts = "#{base}/.github/scripts"
jobs = YAML.safe_load(File.read("#{base}/#{workflow}"), aliases: true).fetch('jobs')
build = 'prepare-build-publish-release'
register = jobs.fetch('register-release-in-log')
abort 'Tagging must follow publication' unless Array(jobs.fetch('tag-and-release')['needs']) == [build]
abort 'Registration must wait for publication and tagging' unless
  register.fetch('needs').sort == [build, 'tag-and-release'] &&
  register['if'] == 'inputs.register-release-immediately && !inputs.dry-run'

# Use the release workflow's actual routing script, never its upload tasks.
steps = jobs.fetch(build).fetch('steps')
presence = steps.index { |s| s['id'] == 'ghp-presence' }
upload = steps.index { |s| s['name'] == 'Publish to GitHub Packages' }
abort 'Package-only uploads must check for existing packages first' unless
  presence && upload && presence < upload && steps[presence].fetch('if').include?('!inputs.publish-to-nexus') &&
  steps[upload].fetch('if').include?("steps.ghp-presence.outputs.missing == 'true'")

routing = steps.find { |s| s['name'] == 'Prepare publication routing init script' }.fetch('run')
init = routing[/<<'GRADLE'\n(.*?)\nGRADLE$/m, 1] or abort 'Missing routing script'
version = '0.0.0-test'
url = "https://maven.pkg.github.com/#{inputs.fetch('github-packages-repository')}"
Dir.mktmpdir do |dir|
  routed = "#{dir}/routed"
  File.write("#{dir}/routing.gradle", init)
  env = { 'OCTOPUS_GITHUB_PACKAGES_PUBLICATIONS' => selectors, 'OCTOPUS_GITHUB_PACKAGES_URL' => url,
          'OCTOPUS_ROUTED_FILE' => routed }
  system(env, './gradlew', 'octopusListRoutedFiles', '--no-configuration-cache', '--no-configure-on-demand',
         '-q', "-PbuildVersion=#{version}", "-Pversion=#{version}", '--init-script', "#{dir}/routing.gradle",
         '--init-script', "#{scripts}/list-routed-files.init.gradle", exception: true)
  rows = File.readlines(routed, chomp: true).map { |line| line.split("\t") }
  abort "Unexpected routing: #{rows}" unless rows.map(&:first).sort ==
    modules.map { |m| "org.octopusden.octopus.license:#{m}:#{version}" }.sort
  rows.each do |gav, repo, files|
    name = gav.split(':')[1]
    abort "Wrong destination or missing POM for #{gav}" unless repo == url && files.split.include?("#{name}-#{version}.pom")
  end

  # Simulate both a first release and retries using the shared helper's fake registry.
  stub = "#{scripts}/test/ghp"
  abort 'Missing fake curl' unless File.executable?("#{stub}/curl")
  sha = 'a' * 40
  check = lambda do |codes, commit, expected|
    Dir.mktmpdir do |state|
      output = "#{state}/output"
      vars = { 'PATH' => "#{stub}:#{ENV.fetch('PATH')}", 'STATE_DIR' => state, 'GHP_CODES' => codes,
               'POM_SHA' => commit, 'VERIFY_PACKAGES_SHA' => 'true', 'OCTOPUS_BUILT_SHA' => sha,
               'BUILD_VERSION' => version, 'ROUTED_FILE' => routed, 'GITHUB_OUTPUT' => output,
               'GITHUB_PACKAGES_USERNAME' => 'test', 'GITHUB_PACKAGES_TOKEN' => 'test' }
      log, status = Open3.capture2e(vars, 'bash', "#{scripts}/github-packages-presence.sh")
      if expected.is_a?(Regexp)
        abort log unless !status.success? && log.match?(expected)
      else
        abort log unless status.success? && File.read(output).strip == expected
        if codes == '200'
          requests = File.readlines("#{state}/calls.log").grep(/^GET /)
          modules.each do |name|
            abort "Missing POM check for #{name}" unless requests.any? { |s| s.include?("/#{name}-#{version}.pom ") }
          end
        end
      end
    end
  end
  check.call('404', sha, 'missing=true')
  check.call('200', sha, 'missing=false')
  check.call('200 404', sha, /Only part of a routed publication/)
  check.call('200', 'b' * 40, /was built from/)
end
puts 'Package-only release checks passed'
